package org.sky.service.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.InvalidEmailException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.CorporateSubscription;
import org.sky.service.model.Option;
import org.sky.service.model.PromoCode;
import org.sky.service.model.Subscription;
import org.sky.service.model.UserSubscription;
import org.sky.service.repository.SubscriptionRepository;
import org.sky.service.service.impl.SmsNotification;

class BillingTest {
  private static final String EMAIL = "guest@example.org";
  private static final String PHONE = "+79991234567";
  private final SubscriptionRepository repository = new SubscriptionRepository(
      "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
  private final List<String> recipients = new ArrayList<>();
  private final List<String> messages = new ArrayList<>();
  private final Billing billing = new Billing(repository, (message, recipient) -> {
    recipients.add(recipient);
    messages.add(message);
  });

  @BeforeEach
  void createTables() {
    repository.initDatabase();
  }

  @Test
  void analyticsReadsBothTypesAndFiltersByDiscountedPriceWithoutCharging() throws Exception {
    var withVr = new UserSubscription("Анна", 100, Subscription.VIP_ZONE, 300);
    withVr.addOption(new Option("Шлем", 7), 2);
    var threshold = new CorporateSubscription("Команда", 50, Subscription.VIP_ZONE, 2, 300);
    var discounted = new UserSubscription("Иван", 110, Subscription.VIP_ZONE, 300);
    discounted.addPromo(new PromoCode("HALF", 50, LocalDate.now().plusDays(1)));
    var standard = new UserSubscription("Ольга", 1000, Subscription.STANDARD_ZONE, 1500);
    billing.registerSubscription(EMAIL, PHONE, withVr);
    billing.registerSubscription("team@example.org", PHONE, threshold);
    billing.registerSubscription("ivan@example.org", PHONE, discounted);
    billing.registerSubscription("olga@example.org", PHONE, standard);

    List<String> vips = billing.findVipClients(new BigDecimal("140.00")).stream()
        .map(Subscription::getEmail).toList();

    assertEquals(List.of(EMAIL), vips);
    assertEquals(3, billing.countByPlan(Subscription.VIP_ZONE));
    assertEquals(1, billing.countByPlan(Subscription.STANDARD_ZONE));
    assertEquals(0, billing.countByPlan(Subscription.BOOTCAMP_ZONE));
    assertEquals(new BigDecimal("1371.00"), billing.calculateTotalRevenue());
    assertEquals(new BigDecimal("300.00"), repository.findByEmail(EMAIL).orElseThrow().getBalance());
    assertTrue(messages.isEmpty());
  }

  @Test
  void largeRegistryTotalPreservesTheLastKopeck() throws Exception {
    billing.registerSubscription(EMAIL, PHONE,
        new UserSubscription("Анна", 100_000_000_000_000d, Subscription.STANDARD_ZONE, 0));
    billing.registerSubscription("team@example.org", PHONE,
        new UserSubscription("Иван", 0.01, Subscription.STANDARD_ZONE, 0));

    assertEquals(new BigDecimal("100000000000000.01"), billing.calculateTotalRevenue());
  }

  @Test
  void paymentUsesOriginalSavedBookingAndOnlySuccessfulChargesSendReceipts() throws Exception {
    var original = new UserSubscription("Иван", 100, Subscription.STANDARD_ZONE, 125);
    var duplicate = new UserSubscription("Елена", 50, Subscription.STANDARD_ZONE, 80);
    billing.registerSubscription(EMAIL, PHONE, original);
    int previousCount = Billing.getTotalOrdersCount();
    BigDecimal previousRevenue = Billing.getTotalRevenue();

    assertThrows(DuplicateSubscriptionException.class,
        () -> billing.registerSubscription("GUEST@example.org", PHONE, duplicate));
    billing.processPaymentByEmail("Guest@example.org");
    assertThrows(InsufficientFundsException.class, () -> billing.processPaymentByEmail(EMAIL));
    assertThrows(SubscriptionNotFoundException.class,
        () -> billing.processPaymentByEmail("absent@example.org"));

    assertEquals(new BigDecimal("25.00"), repository.findByEmail(EMAIL).orElseThrow().getBalance());
    assertEquals(List.of(EMAIL), recipients);
    assertTrue(messages.get(0).contains("100.00"));
    assertEquals(previousCount + 1, Billing.getTotalOrdersCount());
    assertEquals(new BigDecimal("100.00"), Billing.getTotalRevenue().subtract(previousRevenue));
  }

  @Test
  void smsValidatesBeforeDebitAndCanUseTheSavedPhone() throws Exception {
    var sms = new SmsNotification();
    var smsBilling = new Billing(repository, sms);
    var seat = new UserSubscription("Анна", 100, Subscription.STANDARD_ZONE, 150);
    smsBilling.registerSubscription(EMAIL, "89991234567", seat);
    assertEquals(PHONE, sms.receiptContact(repository.findByEmail(EMAIL).orElseThrow()));

    assertThrows(IllegalArgumentException.class, () -> smsBilling.processPaymentByEmail(EMAIL, "123"));
    assertEquals(new BigDecimal("150.00"), repository.findByEmail(EMAIL).orElseThrow().getBalance());

    smsBilling.processPaymentByEmail(EMAIL);
    assertEquals(new BigDecimal("50.00"), repository.findByEmail(EMAIL).orElseThrow().getBalance());
  }

  @Test
  void invalidContactsAndExpiredPromosCannotRegisterBookings() throws Exception {
    var seat = new UserSubscription("Анна", 100, Subscription.STANDARD_ZONE, 150);
    assertThrows(InvalidEmailException.class,
        () -> billing.registerSubscription("guest@example", PHONE, seat));
    assertThrows(IllegalArgumentException.class,
        () -> billing.registerSubscription(EMAIL, "123", seat));
    seat.addPromo(new PromoCode("OLD", 10, LocalDate.now().minusDays(1)));
    assertThrows(PromoCodeExpiredException.class, () -> billing.registerSubscription(EMAIL, PHONE, seat));

    assertEquals(0, billing.getRegisteredCount());
    assertTrue(billing.findVipClients(BigDecimal.ZERO).isEmpty());
    assertEquals(new BigDecimal("0.00"), billing.calculateTotalRevenue());
  }
}

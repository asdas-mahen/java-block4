package org.sky.service.billing;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import lombok.SneakyThrows;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.Subscription;
import org.sky.service.repository.SubscriptionRepository;
import org.sky.service.service.NotificationService;

/** Касса компьютерного клуба. Брони и балансы клиентов хранятся в репозитории. */
public final class Billing {
  private final SubscriptionRepository repository;
  private final NotificationService notificationService;
  private static int totalOrdersCount;
  private static BigDecimal totalRevenue = new BigDecimal("0.00");

  public Billing(SubscriptionRepository repository, NotificationService notificationService) {
    this.repository = Objects.requireNonNull(repository);
    this.notificationService = Objects.requireNonNull(notificationService);
  }

  public void registerSubscription(String email, String phone, Subscription subscription)
      throws DuplicateSubscriptionException, PromoCodeExpiredException {
    subscription.setContacts(email, phone);
    registerSubscription(email, subscription);
  }

  public void registerSubscription(String email, Subscription subscription)
      throws DuplicateSubscriptionException, PromoCodeExpiredException {
    repository.save(email, subscription);
  }

  public int getRegisteredCount() {
    return repository.findAll().size();
  }

  public long countByPlan(String zone) {
    return repository.findAll().stream()
        .filter(subscription -> subscription.getZone().equals(zone))
        .count();
  }

  public List<Subscription> findVipClients(BigDecimal minimum) throws PromoCodeExpiredException {
    Objects.requireNonNull(minimum, "Укажите минимальную сумму чека.");
    return repository.findAll().stream()
        .filter(subscription -> Subscription.VIP_ZONE.equals(subscription.getZone()))
        .filter(subscription -> priceForAnalytics(subscription).compareTo(minimum) > 0)
        .toList();
  }

  /** Стоимость всех зарегистрированных броней с учётом скидок на момент расчёта. */
  public BigDecimal calculateTotalRevenue() throws PromoCodeExpiredException {
    return repository.findAll().stream()
        .map(Billing::priceForAnalytics)
        .reduce(new BigDecimal("0.00"), BigDecimal::add);
  }

  // Stream не объявляет проверяемые исключения. Методы аналитики передают исходное
  // PromoCodeExpiredException вызывающему коду так же, как при расчёте одной брони.
  @SneakyThrows(PromoCodeExpiredException.class)
  private static BigDecimal priceForAnalytics(Subscription subscription) {
    return subscription.calculateBillingPrice();
  }

  public void processPaymentByEmail(String email)
      throws SubscriptionNotFoundException, PromoCodeExpiredException, InsufficientFundsException {
    Subscription subscription = findBooking(email);
    charge(subscription, notificationService.receiptContact(subscription));
  }

  public void processPaymentByEmail(String email, String receiptContact)
      throws SubscriptionNotFoundException, PromoCodeExpiredException, InsufficientFundsException {
    charge(findBooking(email), receiptContact);
  }

  private Subscription findBooking(String email) throws SubscriptionNotFoundException {
    return repository.findByEmail(email).orElseThrow(() ->
        new SubscriptionNotFoundException("Бронь для " + email + " в CyberArena не найдена."));
  }

  private void charge(Subscription subscription, String contact)
      throws SubscriptionNotFoundException, PromoCodeExpiredException, InsufficientFundsException {
    notificationService.validateRecipient(contact);
    BigDecimal amount = subscription.calculateBillingPrice();
    BigDecimal balance = repository.debit(subscription.getEmail(), amount);
    synchronized (Billing.class) {
      totalOrdersCount++;
      totalRevenue = totalRevenue.add(amount);
    }
    String receipt = "Бронь оплачена. Клиент: " + subscription.getOwnerName()
        + ". Сумма: " + amount + " руб. Остаток: " + balance + " руб.";
    notificationService.sendNotification(receipt, contact);
  }

  public static synchronized int getTotalOrdersCount() {
    return totalOrdersCount;
  }

  public static synchronized BigDecimal getTotalRevenue() {
    return totalRevenue;
  }
}

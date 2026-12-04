package org.sky.service.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sky.service.exception.DataAccessException;
import org.sky.service.model.CorporateSubscription;
import org.sky.service.model.Option;
import org.sky.service.model.PromoCode;
import org.sky.service.model.Subscription;
import org.sky.service.model.UserSubscription;

class SubscriptionRepositoryTest {
  private static final String EMAIL = "player@example.org";
  private static final String PHONE = "+79991234567";
  private final String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
  private final SubscriptionRepository repository = new SubscriptionRepository(url);

  @BeforeEach
  void initializeDatabase() {
    repository.initDatabase();
  }

  @Test
  void saveAndLoadRestoresIndividualBookingWithTwoOptionsAndDiscounts() throws Exception {
    LocalDate expiry = LocalDate.now().plusYears(1);
    var original = new UserSubscription("О'Коннор", 1200, Subscription.VIP_ZONE, 5000);
    original.setContacts("Player@Example.org", "89991234567");
    original.addOption(new Option("VR 'A'", 25), 10);
    original.addOption(new Option("VR B", 12.50), 2);
    original.addPromo(new PromoCode("CLUB10", 10, expiry));
    original.addPromo(new PromoCode("VIP5", 5, expiry.plusMonths(1)));
    repository.save(EMAIL, original);

    var reopened = new SubscriptionRepository(url);
    reopened.initDatabase();
    var loaded = assertInstanceOf(UserSubscription.class,
        reopened.findByEmail("PLAYER@example.org").orElseThrow());

    assertEquals("О'Коннор", loaded.getOwnerName());
    assertEquals(EMAIL, loaded.getEmail());
    assertEquals(PHONE, loaded.getPhone());
    assertEquals(original.getBalance(), loaded.getBalance());
    assertEquals(List.of("VR 'A'", "VR B"), loaded.getOptions().stream().map(Option::getName).toList());
    assertEquals(List.of(10, 2), loaded.getOptions().stream().map(Option::getMinutes).toList());
    assertEquals(new BigDecimal("12.50"), loaded.getOptions().get(1).getPricePerMinute());
    assertEquals(List.of("CLUB10", "VIP5"), loaded.getPromos().stream().map(PromoCode::getCode).toList());
    assertEquals(expiry, loaded.getPromos().get(0).getExpirationDate());
    assertEquals(expiry.plusMonths(1), loaded.getPromos().get(1).getExpirationDate());
    assertEquals(original.calculateBillingPrice(), loaded.calculateBillingPrice());
    assertEquals(new BigDecimal("1671.53"), loaded.calculateBillingPrice());
  }

  @Test
  void findAllKeepsGroupSeatsAndDoesNotMixBookings() throws Exception {
    var team = new CorporateSubscription("Команда", 10.03, Subscription.BOOTCAMP_ZONE, 3, 150);
    team.setContacts("team@example.org", PHONE);
    repository.save(team.getEmail(), team);
    var player = new UserSubscription("Игрок", 150, Subscription.STANDARD_ZONE, 200);
    player.setContacts(EMAIL, PHONE);
    player.addOption(new Option("Очки", 7.50));
    repository.save(EMAIL, player);

    List<Subscription> all = repository.findAll();
    assertEquals(List.of(EMAIL, team.getEmail()), all.stream().map(Subscription::getEmail).toList());
    assertEquals(1, all.get(0).getOptions().size());
    var restoredTeam = assertInstanceOf(CorporateSubscription.class, all.get(1));
    assertEquals(3, restoredTeam.getSeatCount());
    assertTrue(restoredTeam.getOptions().isEmpty());
    assertTrue(restoredTeam.getPromos().isEmpty());
    assertEquals(new BigDecimal("60.18"), restoredTeam.calculateBillingPrice());
    assertTrue(repository.findByEmail("missing@example.org").isEmpty());
  }

  @Test
  void failedOptionInsertRollsBackTheEntireBooking() throws Exception {
    var invalid = new UserSubscription("Игрок", 150, Subscription.STANDARD_ZONE, 200);
    invalid.setContacts(EMAIL, PHONE);
    invalid.addOption(new Option("Первая аренда", 3));
    // Цена за минуту не помещается в колонку DECIMAL(19, 2).
    invalid.addOption(new Option("Вторая аренда", new BigDecimal("100000000000000000.00"), 1));

    var failure = assertThrows(DataAccessException.class, () -> repository.save(EMAIL, invalid));
    assertInstanceOf(SQLException.class, failure.getCause());
    assertTrue(repository.findByEmail(EMAIL).isEmpty());

    var corrected = new UserSubscription("Игрок", 150, Subscription.STANDARD_ZONE, 200);
    corrected.setContacts(EMAIL, PHONE);
    repository.save(EMAIL, corrected);
    assertTrue(repository.findByEmail(EMAIL).orElseThrow().getOptions().isEmpty());
  }
}

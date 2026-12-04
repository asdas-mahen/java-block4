package org.sky.service.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.sky.service.exception.InvalidPromoCodeException;
import org.sky.service.exception.InvalidSubscriptionException;
import org.sky.service.exception.PromoCodeExpiredException;

class SubscriptionTest {
  @Test
  void personalVipPriceIncludesBothVrRentalsBeforeDiscount() throws PromoCodeExpiredException {
    var seat = UserSubscription.builder()
        .ownerName("Анна")
        .basePrice(1200)
        .zone("VIP Zone")
        .balance(2000)
        .promo(new PromoCode("TEN", 10, LocalDate.now().plusDays(1)))
        .build();
    seat.addOption(new Option("Шлем A", 25), 10);
    seat.addOption(new Option("Шлем B", 12.50), 2);

    BigDecimal price = seat.calculateBillingPrice();

    // (1200 × 1,4 + 25 × 10 + 12,50 × 2) × 0,9
    assertEquals(new BigDecimal("1759.50"), price);
  }

  @Test
  void discountsApplyInSequenceThroughTheirExpiryDate() throws PromoCodeExpiredException {
    var personal = new UserSubscription("Иван", 100, "Standard Zone", 100);
    var team = new CorporateSubscription("Команда", 10.01, "BootCamp", 5, 100);
    var today = LocalDate.now();
    for (Subscription seat : List.of(personal, team)) {
      seat.addPromo(new PromoCode("TEN", 10, today));
      seat.addPromo(new PromoCode("TWENTY", 20, today.plusDays(1)));
    }

    BigDecimal personalPrice = personal.calculateBillingPrice();
    BigDecimal teamPrice = team.calculateBillingPrice();

    assertEquals(new BigDecimal("72.00"), personalPrice);
    assertEquals(new BigDecimal("72.07"), teamPrice);
  }

  @Test
  void corporateBookingRejectsVrRental() {
    var team = new CorporateSubscription("Команда", 100, "BootCamp", 5, 1000);
    var glasses = new Option("Шлем", 25);

    assertThrows(UnsupportedOperationException.class, () -> team.addOption(glasses, 10));
  }

  @Test
  void invalidPriceOrBlankOwnerPreventsBookingCreation() {
    double[] invalidPrices = {-1, 0, Double.NaN, Double.POSITIVE_INFINITY};

    for (double price : invalidPrices) {
      assertThrows(InvalidSubscriptionException.class,
          () -> new UserSubscription("Анна", price, "Standard Zone", 100));
    }
    assertThrows(InvalidSubscriptionException.class,
        () -> new UserSubscription("  ", 100, "Standard Zone", 100));
  }

  @Test
  void invalidPromosCannotBeCreatedOrAttached() {
    var seat = new UserSubscription("Анна", 100, "Standard Zone", 100);
    var tomorrow = LocalDate.now().plusDays(1);

    assertThrows(InvalidPromoCodeException.class, () -> new PromoCode("BAD CODE", 10, tomorrow));
    assertThrows(InvalidPromoCodeException.class, () -> new PromoCode("BONUS", 101, tomorrow));
    assertThrows(IllegalArgumentException.class, () -> seat.addPromo(null));
  }
}

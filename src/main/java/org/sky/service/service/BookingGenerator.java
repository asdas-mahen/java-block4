package org.sky.service.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import net.datafaker.Faker;
import org.sky.service.billing.Billing;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InvalidEmailException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.model.CorporateSubscription;
import org.sky.service.model.Option;
import org.sky.service.model.PromoCode;
import org.sky.service.model.Subscription;
import org.sky.service.model.UserSubscription;

@RequiredArgsConstructor
public final class BookingGenerator {
  private static final List<String> ZONES =
      List.of(Subscription.STANDARD_ZONE, Subscription.VIP_ZONE, Subscription.BOOTCAMP_ZONE);
  private static final Option CLUB_HEADSET = new Option("VR-очки клуба", 25);
  @NonNull private final Faker faker;

  public void registerClients(Billing billing, int count) throws PromoCodeExpiredException {
    if (count < 0) {
      throw new IllegalArgumentException("Количество новых клиентов не может быть отрицательным.");
    }
    LocalDate expiry = LocalDate.now().plusYears(5);
    PromoCode clubDiscount = new PromoCode("CLUB5", 5, expiry);
    PromoCode teamDiscount = new PromoCode("TEAM10", 10, expiry);
    int startingCount = billing.getRegisteredCount();
    for (int i = 0; i < count; i++) {
      int index = startingCount + i;
      String owner = faker.name().fullName();
      String zone = ZONES.get(index % ZONES.size());
      int price = faker.number().numberBetween(800, 2001);
      Subscription subscription;
      if (index % 2 == 0) {
        // У первого клиента пустой баланс для демонстрации отклонённого платежа.
        subscription = UserSubscription.builder().ownerName(owner).basePrice(price)
            .zone(zone).balance(index == 0 ? 0 : 10000).build();
        if (faker.random().nextBoolean()) {
          subscription.addOption(CLUB_HEADSET, faker.number().numberBetween(1, 31));
        }
      } else {
        subscription = CorporateSubscription.builder().ownerName(owner).basePrice(price)
            .zone(zone).balance(30000).seatCount(faker.number().numberBetween(3, 7))
            .promo(teamDiscount).build();
      }
      if (faker.random().nextBoolean()) {
        subscription.addPromo(clubDiscount);
      }
      String phone = String.format(Locale.ROOT, "+79%09d", faker.number().numberBetween(0, 1_000_000_000));
      registerWithUniqueEmail(billing, subscription, phone, index);
    }
  }

  private void registerWithUniqueEmail(Billing billing, Subscription subscription, String phone, int index)
      throws PromoCodeExpiredException {
    String email = faker.internet().emailAddress();
    long suffix = index + 1L;
    while (true) {
      try {
        billing.registerSubscription(email, phone, subscription);
        return;
      } catch (DuplicateSubscriptionException | InvalidEmailException rejected) {
        email = "player-" + suffix++ + "@example.org";
      }
    }
  }
}

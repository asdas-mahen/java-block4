package org.sky.service.model;

import java.math.BigDecimal;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;
import org.sky.service.exception.InvalidSubscriptionException;

/** Групповая бронь. Баланс соответствует доступному лимиту организации. */
public final class CorporateSubscription extends Subscription {
  @Getter private final int seatCount;

  public CorporateSubscription(String ownerName, double basePrice, String zone, int seatCount,
                               double balance) {
    super(ownerName, basePrice, zone, balance);
    this.seatCount = requireSeats(seatCount);
  }

  public CorporateSubscription(String ownerName, BigDecimal basePrice, String zone, int seatCount,
                               BigDecimal balance) {
    super(ownerName, basePrice, zone, balance);
    this.seatCount = requireSeats(seatCount);
  }

  private static int requireSeats(int seatCount) {
    if (seatCount < 1) {
      throw new InvalidSubscriptionException("Для корпоративной брони требуется хотя бы одно место.");
    }
    return seatCount;
  }

  @Builder
  private CorporateSubscription(String ownerName, double basePrice, String zone, int seatCount,
                                double balance, @Singular("promo") List<PromoCode> promos) {
    this(ownerName, basePrice, zone, seatCount, balance);
    promos.forEach(this::addPromo);
  }

  @Override
  public List<Option> getOptions() {
    return List.of();
  }

  @Override
  public void addOption(Option option) {
    throw new UnsupportedOperationException("Для корпоративной брони аренда VR недоступна.");
  }
}

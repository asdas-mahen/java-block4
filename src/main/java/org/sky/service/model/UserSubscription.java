package org.sky.service.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Builder;
import lombok.Singular;

/** Индивидуальная бронь одного места с возможностью аренды VR-очков. */
public final class UserSubscription extends Subscription {
  private final List<Option> options = new ArrayList<>();

  public UserSubscription(String ownerName, double basePrice, String zone, double balance) {
    super(ownerName, basePrice, zone, balance);
  }

  public UserSubscription(String ownerName, BigDecimal basePrice, String zone, BigDecimal balance) {
    super(ownerName, basePrice, zone, balance);
  }

  @Builder
  private UserSubscription(String ownerName, double basePrice, String zone, double balance,
                           @Singular("promo") List<PromoCode> promos) {
    this(ownerName, basePrice, zone, balance);
    promos.forEach(this::addPromo);
  }

  @Override
  public int getSeatCount() {
    return 1;
  }

  @Override
  public List<Option> getOptions() {
    return List.copyOf(options);
  }

  @Override
  public void addOption(Option option) {
    if (option == null) {
      throw new IllegalArgumentException("Для аренды нужно указать VR-очки.");
    }
    options.add(option);
  }
}

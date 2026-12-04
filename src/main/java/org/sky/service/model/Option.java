package org.sky.service.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import lombok.Getter;

/** Аренда VR-очков с поминутной оплатой. */
@Getter
public final class Option {
  private final String name;
  private final BigDecimal pricePerMinute;
  private final int minutes;

  public Option(String name, double pricePerMinute) {
    this(name, Double.isFinite(pricePerMinute) ? BigDecimal.valueOf(pricePerMinute) : null, 1);
  }

  public Option(String name, BigDecimal pricePerMinute, int minutes) {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("Название VR-очков должно быть заполнено.");
    }
    if (pricePerMinute == null || pricePerMinute.signum() < 0) {
      throw new IllegalArgumentException("Цена минуты должна быть конечной и неотрицательной.");
    }
    if (minutes < 1) {
      throw new IllegalArgumentException("Время аренды должно быть положительным.");
    }
    this.name = name.strip();
    this.pricePerMinute = pricePerMinute.setScale(2, RoundingMode.HALF_UP);
    this.minutes = minutes;
  }

  public BigDecimal calculatePrice() {
    return pricePerMinute.multiply(BigDecimal.valueOf(minutes));
  }
}

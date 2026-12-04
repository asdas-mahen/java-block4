package org.sky.service.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.InvalidSubscriptionException;
import org.sky.service.exception.PromoCodeExpiredException;

/** Бронь компьютерного клуба с тарифом за место и балансом для оплаты. */
public abstract class Subscription {
  public static final String STANDARD_ZONE = "Standard Zone";
  public static final String VIP_ZONE = "VIP Zone";
  public static final String BOOTCAMP_ZONE = "BootCamp";

  @Getter private final String ownerName;
  @Getter private final BigDecimal basePrice;
  @Getter private final String zone;
  private final BigDecimal zoneMultiplier;
  private final List<PromoCode> promos = new ArrayList<>();
  @Getter private BigDecimal balance;
  @Getter private String email;
  @Getter private String phone;

  protected Subscription(String ownerName, BigDecimal basePrice, String zone, BigDecimal balance) {
    if (ownerName == null || ownerName.isBlank()) {
      throw new InvalidSubscriptionException("Имя владельца брони должно быть заполнено.");
    }
    if (basePrice == null || basePrice.signum() <= 0) {
      throw new InvalidSubscriptionException("Базовая цена должна быть положительной.");
    }
    if (balance == null || balance.signum() < 0) {
      throw new InvalidSubscriptionException("Начальный баланс должен быть неотрицательным.");
    }
    this.ownerName = ownerName.strip();
    this.basePrice = basePrice.setScale(2, RoundingMode.HALF_UP);
    if (this.basePrice.signum() == 0) {
      throw new InvalidSubscriptionException("Базовая цена должна составлять хотя бы одну копейку.");
    }
    this.zone = zone == null ? "" : zone.strip();
    this.zoneMultiplier = switch (this.zone) {
      case STANDARD_ZONE -> BigDecimal.ONE;
      case VIP_ZONE -> new BigDecimal("1.4");
      case BOOTCAMP_ZONE -> BigDecimal.valueOf(2);
      default -> throw new InvalidSubscriptionException("Неизвестная игровая зона: " + zone);
    };
    this.balance = balance.setScale(2, RoundingMode.HALF_UP);
  }

  protected Subscription(String ownerName, double basePrice, String zone, double balance) {
    this(ownerName, decimalValue(basePrice), zone, decimalValue(balance));
  }

  private static BigDecimal decimalValue(double amount) {
    if (!Double.isFinite(amount)) {
      throw new InvalidSubscriptionException("Денежная сумма должна быть конечной.");
    }
    return BigDecimal.valueOf(amount);
  }

  public void setContacts(String email, String phone) {
    String normalizedEmail = EmailAddress.normalize(email);
    String normalizedPhone = PhoneNumber.normalize(phone);
    this.email = normalizedEmail;
    this.phone = normalizedPhone;
  }

  public void debit(BigDecimal amount) throws InsufficientFundsException {
    if (amount == null || amount.signum() < 0) {
      throw new IllegalArgumentException("Сумма списания должна быть неотрицательной.");
    }
    BigDecimal payment = amount.setScale(2, RoundingMode.UNNECESSARY);
    if (balance.compareTo(payment) < 0) {
      throw new InsufficientFundsException(
          "Для оплаты нужно " + payment + " руб., доступно " + balance + " руб.");
    }
    balance = balance.subtract(payment);
  }

  public void addPromo(PromoCode promo) {
    if (promo == null) {
      throw new IllegalArgumentException("Укажите промокод для добавления.");
    }
    promos.add(promo);
  }

  public List<PromoCode> getPromos() {
    return List.copyOf(promos);
  }

  public final BigDecimal calculateBillingPrice() throws PromoCodeExpiredException {
    BigDecimal subtotal = basePrice.multiply(zoneMultiplier).multiply(BigDecimal.valueOf(getSeatCount()));
    for (Option option : getOptions()) {
      subtotal = subtotal.add(option.calculatePrice());
    }
    LocalDate today = LocalDate.now();
    for (PromoCode promo : promos) {
      subtotal = promo.applyTo(subtotal, today);
    }
    return subtotal.setScale(2, RoundingMode.HALF_UP);
  }

  public abstract int getSeatCount();

  public abstract List<Option> getOptions();

  public abstract void addOption(Option option);

  public final void addOption(Option option, int minutes) {
    if (option == null) {
      throw new IllegalArgumentException("Для аренды нужно указать VR-очки.");
    }
    addOption(new Option(option.getName(), option.getPricePerMinute(), minutes));
  }
}

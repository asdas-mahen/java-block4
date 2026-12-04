package org.sky.service.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.regex.Pattern;
import lombok.Getter;
import lombok.ToString;
import org.sky.service.exception.InvalidPromoCodeException;
import org.sky.service.exception.PromoCodeExpiredException;

@ToString
@Getter
public final class PromoCode {
  private static final Pattern CODE = Pattern.compile("[\\p{L}\\p{N}]+(?:[-_][\\p{L}\\p{N}]+)*");
  private final String code;
  private final int discountPercent;
  private final LocalDate expirationDate;

  public PromoCode(String code, int discountPercent, LocalDate expirationDate) {
    if (code == null || !CODE.matcher(code).matches()) {
      throw new InvalidPromoCodeException("Код должен состоять из букв или цифр. Разделители: - и _.");
    }
    if (discountPercent < 0 || discountPercent > 100) {
      throw new InvalidPromoCodeException("Скидка должна быть от 0 до 100 процентов.");
    }
    if (expirationDate == null) {
      throw new InvalidPromoCodeException("Укажите дату окончания действия промокода.");
    }
    this.code = code;
    this.discountPercent = discountPercent;
    this.expirationDate = expirationDate;
  }

  BigDecimal applyTo(BigDecimal amount, LocalDate date) throws PromoCodeExpiredException {
    if (date.isAfter(expirationDate)) {
      throw new PromoCodeExpiredException(
          "Срок действия промокода " + code + " истёк " + expirationDate + ".");
    }
    return amount.multiply(BigDecimal.valueOf(100 - discountPercent)).movePointLeft(2);
  }
}

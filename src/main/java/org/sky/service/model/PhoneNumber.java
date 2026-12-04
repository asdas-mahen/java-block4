package org.sky.service.model;

import java.util.regex.Pattern;

public final class PhoneNumber {
  private static final Pattern INTERNATIONAL = Pattern.compile("\\+[1-9][0-9]{9,14}");
  private static final Pattern RUSSIAN_LOCAL = Pattern.compile("8[0-9]{10}");

  private PhoneNumber() {}

  public static String normalize(String phone) {
    if (phone != null && RUSSIAN_LOCAL.matcher(phone).matches()) {
      return "+7" + phone.substring(1);
    }
    if (phone == null || !INTERNATIONAL.matcher(phone).matches()) {
      throw new IllegalArgumentException("Некорректный номер телефона: " + phone);
    }
    return phone;
  }
}

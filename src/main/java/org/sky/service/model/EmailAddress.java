package org.sky.service.model;

import java.util.Locale;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.sky.service.exception.InvalidEmailException;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EmailAddress {
  private static final Pattern EMAIL = Pattern.compile(
      "[\\w%+-]+(?:\\.[\\w%+-]+)*@(?:[a-zA-Z0-9]+(?:-[a-zA-Z0-9]+)*\\.)+[a-zA-Z]{2,}");

  public static String normalize(String email) {
    if (email == null || !EMAIL.matcher(email).matches()) {
      throw new InvalidEmailException("Некорректный адрес электронной почты: " + email);
    }
    return email.toLowerCase(Locale.ROOT);
  }
}

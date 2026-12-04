package org.sky.service;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.sky.service.billing.Billing;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.InvalidEmailException;
import org.sky.service.exception.InvalidPromoCodeException;
import org.sky.service.exception.InvalidSubscriptionException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.PromoCode;
import org.sky.service.model.Subscription;
import org.sky.service.model.UserSubscription;

final class ExceptionDemo {
  private ExceptionDemo() {}

  static void run(Billing billing, List<Subscription> clients) throws Exception {
    System.out.println("\nДемонстрация исключений:");
    Subscription existing = clients.get(0);
    String phone = existing.getPhone();
    String freeEmail = unusedEmail(clients);
    var sample = new UserSubscription("Гость", 100, Subscription.STANDARD_ZONE, 0);
    show(InvalidSubscriptionException.class, () ->
        new UserSubscription("", 100, Subscription.STANDARD_ZONE, 100));
    show(InvalidEmailException.class, () -> billing.registerSubscription("guest@", phone, sample));
    show(IllegalArgumentException.class, () -> billing.registerSubscription(freeEmail, "123", sample));
    show(InvalidPromoCodeException.class, () -> new PromoCode("SALE", 120, LocalDate.now()));
    show(DuplicateSubscriptionException.class, () ->
        billing.registerSubscription(existing.getEmail(), existing));
    show(SubscriptionNotFoundException.class, () -> billing.processPaymentByEmail(freeEmail));

    sample.addPromo(new PromoCode("OLD", 15, LocalDate.now().minusDays(1)));
    show(PromoCodeExpiredException.class, () -> billing.registerSubscription(freeEmail, phone, sample));
    for (Subscription client : clients) {
      if (client.getBalance().compareTo(client.calculateBillingPrice()) < 0) {
        show(InsufficientFundsException.class, () -> billing.processPaymentByEmail(client.getEmail()));
        break;
      }
    }
    System.out.printf("Клиентов до и после отклонённых операций: %d и %d.%n",
        clients.size(), billing.getRegisteredCount());
  }

  private static String unusedEmail(List<Subscription> clients) {
    Set<String> emails = new HashSet<>();
    for (Subscription client : clients) {
      emails.add(client.getEmail());
    }
    int index = 0;
    String email;
    do {
      email = "guest-" + index++ + "@demo.invalid";
    } while (emails.contains(email));
    return email;
  }

  @FunctionalInterface
  private interface Example {
    void run() throws Exception;
  }

  private static void show(Class<? extends Exception> expected, Example example) throws Exception {
    try {
      example.run();
    } catch (Exception error) {
      if (!expected.isInstance(error)) {
        throw error;
      }
      System.out.println("  " + error.getClass().getSimpleName() + ": " + error.getMessage());
      return;
    }
    throw new IllegalStateException("Ожидалось исключение " + expected.getSimpleName());
  }
}

package org.sky.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import net.datafaker.Faker;
import org.sky.service.billing.Billing;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.Subscription;
import org.sky.service.repository.SubscriptionRepository;
import org.sky.service.service.BookingGenerator;
import org.sky.service.service.impl.EmailNotification;
import org.sky.service.service.impl.SmsNotification;

public final class Main {
  private Main() {}

  public static void main(String[] args) throws Exception {
    var repository = new SubscriptionRepository("jdbc:h2:./data/skyservice_db");
    repository.initDatabase();
    var billing = new Billing(repository, new EmailNotification());
    boolean firstRun = billing.getRegisteredCount() == 0;
    System.out.println("Компьютерный клуб. Блок 4, часть 1. Вариант 27");
    if (firstRun) {
      new BookingGenerator(new Faker(Locale.ENGLISH)).registerClients(billing, 30);
      System.out.println("Первый запуск: в файловую базу H2 добавлены 30 клиентов.");
    } else {
      System.out.println("Повторный запуск: клиенты прочитаны из файловой базы H2.");
    }

    printStatistics(billing);
    List<Subscription> clients = repository.findAll();
    if (firstRun) {
      demonstratePayments(billing, new Billing(repository, new SmsNotification()), clients);
    }
    ExceptionDemo.run(billing, clients);
  }

  private static void printStatistics(Billing billing) throws PromoCodeExpiredException {
    System.out.println("Зарегистрировано клиентов: " + billing.getRegisteredCount());
    for (String zone : List.of(Subscription.STANDARD_ZONE, Subscription.VIP_ZONE, Subscription.BOOTCAMP_ZONE)) {
      System.out.printf("  %s: %d%n", zone, billing.countByPlan(zone));
    }
    System.out.println("Расчётная выручка по всем броням: " + billing.calculateTotalRevenue() + " руб.");
    BigDecimal minimum = new BigDecimal("2000.00");
    List<Subscription> vipClients = billing.findVipClients(minimum);
    System.out.printf("%nVIP-клиенты с чеком дороже %s руб.: %d%n", minimum, vipClients.size());
    for (Subscription client : vipClients) {
      System.out.printf("  %s — %s руб.%n", client.getOwnerName(), client.calculateBillingPrice());
    }
  }

  private static void demonstratePayments(Billing emailBilling, Billing smsBilling, List<Subscription> clients)
      throws PromoCodeExpiredException, InsufficientFundsException, SubscriptionNotFoundException {
    System.out.println("\nОплата и отправка чеков:");
    int paid = 0;
    for (Subscription client : clients) {
      if (client.getBalance().compareTo(client.calculateBillingPrice()) >= 0) {
        Billing cashier = paid % 2 == 0 ? emailBilling : smsBilling;
        cashier.processPaymentByEmail(client.getEmail());
        if (++paid == 4) {
          break;
        }
      }
    }
    System.out.printf("Оплачено заказов: %d. Получено: %s руб.%n",
        Billing.getTotalOrdersCount(), Billing.getTotalRevenue());
  }
}

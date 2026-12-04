package org.sky.service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import net.datafaker.Faker;
import org.junit.jupiter.api.Test;
import org.sky.service.billing.Billing;
import org.sky.service.model.Subscription;
import org.sky.service.repository.SubscriptionRepository;
import org.sky.service.service.impl.EmailNotification;

class BookingGeneratorTest {
  @Test
  void repeatingFakerSeedKeepsOriginalBookingsAndRegistersNewAddresses() throws Exception {
    var repository = new SubscriptionRepository("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
    repository.initDatabase();
    var billing = new Billing(repository, new EmailNotification());
    var first = new BookingGenerator(new Faker(Locale.ENGLISH, new Random(27)));
    var repeat = new BookingGenerator(new Faker(Locale.ENGLISH, new Random(27)));
    first.registerClients(billing, 6);
    List<String> originalEmails = repository.findAll().stream().map(Subscription::getEmail).toList();

    repeat.registerClients(billing, 6);

    List<Subscription> subscriptions = repository.findAll();
    List<String> emails = subscriptions.stream().map(Subscription::getEmail).toList();
    assertEquals(12, emails.size());
    assertEquals(12, emails.stream().distinct().count());
    assertTrue(emails.containsAll(originalEmails));
    assertTrue(subscriptions.stream().allMatch(s -> s.getPhone().startsWith("+")));
    assertEquals(4, billing.countByPlan(Subscription.VIP_ZONE));
  }
}

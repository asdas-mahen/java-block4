package org.sky.service.service.impl;

import org.sky.service.model.PhoneNumber;
import org.sky.service.model.Subscription;
import org.sky.service.service.NotificationService;

public final class SmsNotification implements NotificationService {
  @Override
  public String receiptContact(Subscription subscription) {
    return subscription.getPhone();
  }

  @Override
  public void validateRecipient(String recipient) {
    PhoneNumber.normalize(recipient);
  }

  @Override
  public void sendNotification(String message, String recipient) {
    System.out.printf("[SMS] %s — %s%n", PhoneNumber.normalize(recipient), message);
  }
}

package org.sky.service.service;

import org.sky.service.model.Subscription;

@FunctionalInterface
public interface NotificationService {
  void sendNotification(String message, String recipient);

  default String receiptContact(Subscription subscription) {
    return subscription.getEmail();
  }

  default void validateRecipient(String recipient) {
    if (recipient == null || recipient.isBlank()) {
      throw new IllegalArgumentException("Укажите получателя чека.");
    }
  }
}

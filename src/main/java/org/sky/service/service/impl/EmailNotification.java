package org.sky.service.service.impl;

import org.sky.service.model.EmailAddress;
import org.sky.service.service.NotificationService;

public final class EmailNotification implements NotificationService {
  @Override
  public void validateRecipient(String recipient) {
    EmailAddress.normalize(recipient);
  }

  @Override
  public void sendNotification(String message, String recipient) {
    System.out.printf("[EMAIL] %s — %s%n", EmailAddress.normalize(recipient), message);
  }
}

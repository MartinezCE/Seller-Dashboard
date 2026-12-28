package com.hackerrank.challenge.service.notification;

/**
 * Thrown by a {@link NotificationChannel} when a send fails and the delivery
 * should be retried (up to the attempt cap) by the scheduled job.
 */
public class NotificationDeliveryException extends RuntimeException {

  public NotificationDeliveryException(String message) {
    super(message);
  }

  public NotificationDeliveryException(String message, Throwable cause) {
    super(message, cause);
  }
}

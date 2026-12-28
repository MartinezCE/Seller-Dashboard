package com.hackerrank.challenge.service.notification;

import com.hackerrank.challenge.dto.PriorityLevel;

/**
 * A delivery channel for escalation notifications (email/log today; Slack/SMS
 * later). To add a channel: create a new {@code @Component} implementing this
 * interface — the dispatcher picks it up automatically and does not change.
 *
 * Implementations must not include buyer PII (no email, phone, nor name) in
 * the delivered message.
 */
public interface NotificationChannel {

  /** Stable channel name persisted for idempotency (e.g. "email-log"). */
  String name();

  /**
   * Delivers the escalation message. Throws {@link NotificationDeliveryException}
   * when the send fails and should be retried by the scheduled job.
   */
  void send(NotificationMessage message);

  /**
   * PII-free escalation payload: question/order references, level, score and
   * question text. Never buyer contact data.
   */
  record NotificationMessage(
      java.util.UUID questionId,
      java.util.UUID orderId,
      java.util.UUID sellerId,
      PriorityLevel level,
      int score,
      String questionText) {
  }
}

package com.hackerrank.challenge.service.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default channel: simulates an email by logging it (no real SMTP in this
 * environment). The message never includes buyer PII — only references, level,
 * score and the question text.
 */
@Component
public class EmailLogNotificationChannel implements NotificationChannel {

  private static final Logger log = LoggerFactory.getLogger(EmailLogNotificationChannel.class);

  @Override
  public String name() {
    return "email-log";
  }

  @Override
  public void send(NotificationMessage message) {
    log.info("[notification:{}] question={} order={} seller={} level={} score={} text=\"{}\"",
        name(), message.questionId(), message.orderId(), message.sellerId(),
        message.level(), message.score(), message.questionText());
  }
}

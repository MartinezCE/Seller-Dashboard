package com.hackerrank.challenge.service.notification;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test channel proving extensibility: registered as a Spring bean, the
 * dispatcher picks it up automatically without any change to
 * {@link NotificationService}. Records every send and can be told to fail the
 * next N attempts.
 */
@Component
public class FakeNotificationChannel implements NotificationChannel {

  final List<NotificationMessage> sent = new ArrayList<>();
  int sendAttempts;
  private final AtomicInteger failuresLeft = new AtomicInteger(0);

  @Override
  public String name() {
    return "fake";
  }

  @Override
  public void send(NotificationMessage message) {
    sendAttempts++;
    if (failuresLeft.getAndDecrement() > 0) {
      throw new NotificationDeliveryException("fake channel forced failure");
    }
    sent.add(message);
  }

  void failNext(int times) {
    failuresLeft.set(times);
  }

  void reset() {
    sent.clear();
    sendAttempts = 0;
    failuresLeft.set(0);
  }
}

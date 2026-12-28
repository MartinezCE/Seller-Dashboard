package com.hackerrank.challenge.domain;

/**
 * Delivery state of a notification record: SENT counts as "already notified"
 * for idempotency; FAILED (attempts &lt; 3) is retried by the scheduled job.
 */
public enum NotificationStatus {
  PENDING,
  SENT,
  FAILED
}

package com.hackerrank.challenge.domain;

import com.hackerrank.challenge.dto.PriorityLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One delivery attempt record for a (question, level, channel) tuple. Used for
 * idempotency: a SENT row means that level was already notified on that
 * channel and must not be repeated; a FAILED row is retried (a failure does
 * not count as "already notified").
 */
@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor
public class Notification {

  public static final int MAX_ATTEMPTS = 3;

  @Id
  private UUID id;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @Column(name = "question_id", nullable = false)
  private UUID questionId;

  @Column(nullable = false, length = 30)
  private String channel;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PriorityLevel level;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private NotificationStatus status;

  @Column(nullable = false)
  private int attempts;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Column(name = "sent_at")
  private OffsetDateTime sentAt;

  public Notification(UUID id, UUID sellerId, UUID questionId, String channel, PriorityLevel level,
      OffsetDateTime createdAt) {
    this.id = id;
    this.sellerId = sellerId;
    this.questionId = questionId;
    this.channel = channel;
    this.level = level;
    this.status = NotificationStatus.PENDING;
    this.attempts = 0;
    this.createdAt = createdAt;
  }

  public void markSent(OffsetDateTime sentAt) {
    this.status = NotificationStatus.SENT;
    this.attempts++;
    this.sentAt = sentAt;
  }

  public void markFailed() {
    this.status = NotificationStatus.FAILED;
    this.attempts++;
  }

  /** Whether this record can be retried (failed and under the attempt cap). */
  public boolean isRetryable() {
    return this.status == NotificationStatus.FAILED && this.attempts < MAX_ATTEMPTS;
  }
}

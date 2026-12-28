package com.hackerrank.challenge.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "questions")
@Getter
@NoArgsConstructor
public class Question {

  @Id
  private UUID id;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumns({
      @JoinColumn(name = "order_id", referencedColumnName = "id", insertable = false, updatable = false),
      @JoinColumn(name = "seller_id", referencedColumnName = "seller_id", insertable = false, updatable = false)
  })
  private Order order;

  @Column(name = "order_item_id")
  private UUID orderItemId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumns({
      @JoinColumn(name = "order_item_id", referencedColumnName = "id", insertable = false, updatable = false),
      @JoinColumn(name = "order_id", referencedColumnName = "order_id", insertable = false, updatable = false)
  })
  private OrderItem orderItem;

  @Column(name = "question_text", nullable = false, length = 2000)
  private String questionText;

  @Column(name = "answer_text", length = 2000)
  private String answerText;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private QuestionStatus status;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Column(name = "answered_at")
  private OffsetDateTime answeredAt;

  public Question(UUID id, UUID sellerId, UUID orderId, UUID orderItemId, String questionText,
      OffsetDateTime createdAt) {
    this.id = id;
    this.sellerId = sellerId;
    this.orderId = orderId;
    this.orderItemId = orderItemId;
    this.questionText = questionText;
    this.status = QuestionStatus.OPEN;
    this.createdAt = createdAt;
  }

  /**
   * Resolves the question with the seller's answer. At most one answer per
   * question: callers must check the status is OPEN before invoking this.
   */
  public void resolveWithAnswer(String answer, OffsetDateTime answeredAt) {
    if (this.status != QuestionStatus.OPEN) {
      throw new IllegalStateException("Question is already resolved");
    }
    this.answerText = answer;
    this.answeredAt = answeredAt;
    this.status = QuestionStatus.RESOLVED;
  }

  /**
   * Resolves the question without an answer (manual close). The question keeps
   * a null answerText/answeredAt.
   */
  public void resolveManually(OffsetDateTime resolvedAt) {
    if (this.status != QuestionStatus.OPEN) {
      throw new IllegalStateException("Question is already resolved");
    }
    this.status = QuestionStatus.RESOLVED;
    this.answeredAt = resolvedAt;
  }
}

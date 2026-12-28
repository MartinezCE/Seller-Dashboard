package com.hackerrank.challenge.service.notification;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Consumes the escalation event after the creating transaction commits, so a
 * notification is never sent for a question that ends up rolled back.
 */
@Component
public class QuestionEscalationListener {

  private final NotificationService notificationService;

  public QuestionEscalationListener(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onQuestionEscalated(QuestionEscalatedEvent event) {
    notificationService.evaluateAndNotify(event.questionId());
  }
}

package com.hackerrank.challenge.service.notification;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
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

  // REQUIRES_NEW is mandatory in AFTER_COMMIT: the publishing transaction is already
  // finished, and joining it would silently drop the Notification record.
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onQuestionEscalated(QuestionEscalatedEvent event) {
    notificationService.evaluateAndNotify(event.questionId());
  }
}

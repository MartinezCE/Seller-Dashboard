package com.hackerrank.challenge.service.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled job (every minute). Two duties:
 * - retry failed notification deliveries still under the attempt cap;
 * - reevaluate OPEN questions from the last 30 days, because the waiting-time
 * score changes with the clock and a question can escalate to HIGH/CRITICAL
 * without any new event.
 */
@Component
public class QuestionNotificationJob {

  private static final Logger log = LoggerFactory.getLogger(QuestionNotificationJob.class);

  private final NotificationService notificationService;
  private final QuestionReevaluationService reevaluationService;

  public QuestionNotificationJob(NotificationService notificationService,
      QuestionReevaluationService reevaluationService) {
    this.notificationService = notificationService;
    this.reevaluationService = reevaluationService;
  }

  @Scheduled(fixedRate = 60_000)
  public void run() {
    try {
      notificationService.retryFailed();
      reevaluationService.reevaluateOpenQuestions();
    } catch (RuntimeException e) {
      log.warn("notification job failed: {}", e.toString());
    }
  }
}

package com.hackerrank.challenge.service.notification;

import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.service.scoring.QuestionPriorityService;
import com.hackerrank.challenge.service.scoring.QuestionScore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Reevaluates OPEN questions from the last 30 days, recomputing the score so
 * the waiting-time points (which move with the clock) can escalate a question
 * to HIGH/CRITICAL and trigger the corresponding notification. Split into
 * per-question transactions so one failure does not roll back the whole batch.
 */
@Service
public class QuestionReevaluationService {

  private final QuestionRepository questionRepository;
  private final QuestionPriorityService priorityService;
  private final NotificationService notificationService;

  public QuestionReevaluationService(QuestionRepository questionRepository,
      QuestionPriorityService priorityService, NotificationService notificationService) {
    this.questionRepository = questionRepository;
    this.priorityService = priorityService;
    this.notificationService = notificationService;
  }

  /**
   * Reevaluates every OPEN question in the 30-day window, one transaction each.
   */
  public void reevaluateOpenQuestions() {
    OffsetDateTime now = OffsetDateTime.now();
    List<Question> open = questionRepository.findByStatusAndCreatedAtAfter(
        QuestionStatus.OPEN, now.minusDays(30));
    for (Question question : open) {
      try {
        reevaluateOne(question.getId(), now);
      } catch (RuntimeException e) {
        // isolate per-question failures; logged inside
      }
    }
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void reevaluateOne(java.util.UUID questionId, OffsetDateTime now) {
    questionRepository.findById(questionId).ifPresent(question -> {
      if (question.getStatus() != QuestionStatus.OPEN) {
        return;
      }
      QuestionScore score = priorityService.score(question, now);
      notificationService.escalateIfWarranted(question, score);
    });
  }
}

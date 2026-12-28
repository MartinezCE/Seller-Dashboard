package com.hackerrank.challenge.service.notification;

import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.service.scoring.QuestionPriorityService;
import com.hackerrank.challenge.service.scoring.QuestionScore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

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
  private static final Logger log = LoggerFactory.getLogger(QuestionReevaluationService.class);

  private final NotificationService notificationService;
  private final TransactionTemplate perQuestionTx;

  public QuestionReevaluationService(QuestionRepository questionRepository,
      QuestionPriorityService priorityService, NotificationService notificationService,
      PlatformTransactionManager txManager) {
    // Programmatic (not @Transactional): reevaluateOne is called from this same
    // class, where the Spring proxy does not apply.
    this.perQuestionTx = new TransactionTemplate(txManager);
    this.perQuestionTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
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
        // isolate per-question failures so one bad row doesn't stop the batch
        log.warn("reevaluation failed for question={}: {}", question.getId(), e.toString());
      }
    }
  }

  void reevaluateOne(UUID questionId, OffsetDateTime now) {
    perQuestionTx.executeWithoutResult(status ->
        questionRepository.findByIdWithOrder(questionId).ifPresent(question -> {
          if (question.getStatus() != QuestionStatus.OPEN) {
            return;
          }
          QuestionScore score = priorityService.score(question, now);
          notificationService.escalateIfWarranted(question, score);
        }));
  }
}

package com.hackerrank.challenge.service.notification;

import com.hackerrank.challenge.domain.Notification;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.dto.PriorityLevel;
import com.hackerrank.challenge.repository.NotificationRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.service.scoring.QuestionPriorityService;
import com.hackerrank.challenge.service.scoring.QuestionScore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Notification dispatcher. Sends escalation notifications to every registered
 * {@link NotificationChannel}, honoring the exact idempotency/escalation rule:
 *
 * - never repeat a notice already SENT for the same (question, level, channel);
 * - never notify a level lower than or equal to one already SENT for that
 * question (only escalate upwards);
 * - a FAILED send at the same level IS retried (a failure does not count as
 * "already notified"), up to {@link Notification#MAX_ATTEMPTS} attempts.
 *
 * Channels are discovered from the Spring context, so adding a new channel is
 * adding a class — this dispatcher does not change. Messages never carry buyer
 * PII.
 */
@Service
public class NotificationService {

  private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

  private final NotificationRepository notificationRepository;
  private final QuestionRepository questionRepository;
  private final OrderRepository orderRepository;
  private final QuestionPriorityService priorityService;
  private final List<NotificationChannel> channels;

  public NotificationService(NotificationRepository notificationRepository,
      QuestionRepository questionRepository, OrderRepository orderRepository,
      QuestionPriorityService priorityService, List<NotificationChannel> channels) {
    this.notificationRepository = notificationRepository;
    this.questionRepository = questionRepository;
    this.orderRepository = orderRepository;
    this.priorityService = priorityService;
    this.channels = channels;
  }

  /**
   * Evaluates the question's current score and escalates if warranted. Runs in
   * the current transaction, loading the question and its order (the score
   * computation needs the order total and status).
   */
  @Transactional
  public void evaluateAndNotify(UUID questionId) {
    questionRepository.findById(questionId).ifPresent(this::notifyIfOpen);
  }

  /**
   * Shared evaluation path for an already-loaded question: scores it against
   * its order and escalates if warranted. No-op when the question is no
   * longer OPEN or its order cannot be found. Used by both
   * {@link #evaluateAndNotify(UUID)} (loads by id first) and
   * {@link #retryFailed()} (already holds the entity).
   */
  private void notifyIfOpen(Question question) {
    if (question.getStatus() != QuestionStatus.OPEN) {
      return;
    }
    Order order = orderRepository.findById(question.getOrderId()).orElse(null);
    if (order == null) {
      return;
    }
    QuestionScore score = priorityService.score(question, order, OffsetDateTime.now());
    escalateIfWarranted(question, score);
  }

  /**
   * Sends to every channel when the level warrants escalation. Skips levels
   * already SENT (or lower than an already-sent level) per question; retries
   * failed deliveries at the same level. Caller must provide a managed
   * question entity (the score computation needs the lazy order/items graph).
   */
  public void escalateIfWarranted(Question question, QuestionScore score) {
    if (!isEscalationLevel(score.level())) {
      return;
    }
    for (NotificationChannel channel : channels) {
      notifyChannel(question, score, channel);
    }
  }

  private void notifyChannel(Question question, QuestionScore score, NotificationChannel channel) {
    UUID questionId = question.getId();
    PriorityLevel level = score.level();

    // Highest level already SENT for this question on this channel: never
    // notify a level <= that (only escalate upwards).
    Optional<PriorityLevel> highestSent = notificationRepository.findByQuestionId(questionId).stream()
        .filter(n -> n.getChannel().equals(channel.name()))
        .filter(n -> n.getStatus() == com.hackerrank.challenge.domain.NotificationStatus.SENT)
        .map(Notification::getLevel)
        .max(Comparator.naturalOrder());
    if (highestSent.isPresent() && level.ordinal() <= highestSent.get().ordinal()) {
      return;
    }

    // Idempotency per (question, level, channel): reuse the row if present.
    Notification notification = notificationRepository
        .findByQuestionIdAndChannelAndLevel(questionId, channel.name(), level)
        .orElse(null);
    if (notification != null && notification.getStatus() == com.hackerrank.challenge.domain.NotificationStatus.SENT) {
      return; // already notified with success
    }
    if (notification != null && !notification.isRetryable()) {
      return; // failed and out of attempts
    }

    if (notification == null) {
      notification = new Notification(UUID.randomUUID(), question.getSellerId(), questionId,
          channel.name(), level, OffsetDateTime.now());
    }

    NotificationChannel.NotificationMessage message = new NotificationChannel.NotificationMessage(
        questionId, question.getOrderId(), question.getSellerId(), level, score.score(),
        question.getQuestionText());
    try {
      channel.send(message);
      notification.markSent(OffsetDateTime.now());
    } catch (RuntimeException e) {
      notification.markFailed();
      log.warn("[notification:{}] question={} level={} delivery failed (attempt {}): {}",
          channel.name(), questionId, level, notification.getAttempts(), e.toString());
    }
    notificationRepository.save(notification);
  }

  /**
   * Retries failed deliveries still under the attempt cap. Invoked by the
   * scheduled job; each record is re-evaluated against the current score.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void retryFailed() {
    List<Notification> retryable = notificationRepository.findRetryable(Notification.MAX_ATTEMPTS);
    for (Notification record : retryable) {
      questionRepository.findByIdWithOrder(record.getQuestionId()).ifPresent(question -> {
        if (question.getStatus() == QuestionStatus.OPEN) {
          notifyIfOpen(question); // re-evaluates level; retries only if still escalating
        }
      });
    }
  }

  public static boolean isEscalationLevel(PriorityLevel level) {
    return level == PriorityLevel.HIGH || level == PriorityLevel.CRITICAL;
  }
}

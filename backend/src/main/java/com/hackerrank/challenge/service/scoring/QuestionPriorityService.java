package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.dto.PriorityLevel;
import com.hackerrank.challenge.dto.ScoreBreakdown;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregates every {@link QuestionPriorityStrategy} into the 0-100 importance
 * score of a question. The score is computed on the fly (never persisted) so
 * waiting-time points move with the clock; the breakdown is exposed with the
 * score and its parts always sum to the total.
 *
 * Queue ordering: higher score first; ties broken by oldest question first.
 *
 * To add a rule: create a new @Component implementing
 * {@link QuestionPriorityStrategy} and add its key to the breakdown mapping
 * below. The aggregation/ordering logic here does not change.
 */
@Service
public class QuestionPriorityService {

  private final List<QuestionPriorityStrategy> strategies;

  public QuestionPriorityService(List<QuestionPriorityStrategy> strategies) {
    this.strategies = strategies;
  }

  public QuestionScore score(Question question, OffsetDateTime now) {
    Order order = question.getOrder();
    return score(question, order, now);
  }

  /**
   * Scores a question against an explicitly provided order. Use this when the
   * caller already holds the managed order (the question's lazy order proxy
   * may not be initialized).
   */
  public QuestionScore score(Question question, Order order, OffsetDateTime now) {
    BigDecimal orderTotalArs = totalOf(order);
    Map<String, Integer> parts = new LinkedHashMap<>();
    for (QuestionPriorityStrategy strategy : strategies) {
      parts.merge(strategy.key(), strategy.score(question, order, orderTotalArs, now), Integer::sum);
    }
    ScoreBreakdown breakdown = new ScoreBreakdown(
        parts.getOrDefault("waiting", 0),
        parts.getOrDefault("orderValue", 0),
        parts.getOrDefault("complaintKeyword", 0),
        parts.getOrDefault("orderStatus", 0));
    int total = breakdown.total();
    return new QuestionScore(total, PriorityLevel.fromScore(total), breakdown);
  }

  /**
   * Orders questions by importance: score descending, ties broken by oldest
   * first (a question that has waited longer wins the tie).
   */
  public Comparator<Question> queueOrder(OffsetDateTime now) {
    Map<java.util.UUID, Integer> scores = new java.util.HashMap<>();
    return Comparator
        .comparingInt((Question q) -> scores.computeIfAbsent(q.getId(), id -> score(q, now).score()))
        .reversed()
        .thenComparing(Question::getCreatedAt);
  }

  private BigDecimal totalOf(Order order) {
    BigDecimal total = BigDecimal.ZERO;
    for (OrderItem item : order.getItems()) {
      total = total.add(item.getUnitPriceArs().multiply(BigDecimal.valueOf(item.getQuantity())));
    }
    return total;
  }
}

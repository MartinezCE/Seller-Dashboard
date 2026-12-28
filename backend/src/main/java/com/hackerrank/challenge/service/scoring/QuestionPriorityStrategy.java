package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.Question;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * One scoring criterion for question priority. Each implementation contributes
 * a bounded, non-negative number of points; the aggregator sums them into the
 * 0-100 score. To add a new criterion, add a new @Component implementing this
 * interface and register its key in the aggregator's breakdown — the central
 * dispatcher does not change.
 */
public interface QuestionPriorityStrategy {

  /** Stable key used in the score breakdown (e.g. "waiting"). */
  String key();

  /** Points contributed for this question (0 if the criterion does not apply). */
  int score(Question question, Order order, BigDecimal orderTotalArs, OffsetDateTime now);
}

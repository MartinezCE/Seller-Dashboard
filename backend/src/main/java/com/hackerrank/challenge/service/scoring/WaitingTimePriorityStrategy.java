package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.Question;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Waiting time: 1 point per full hour since the question was created, capped
 * at 40 points.
 */
@Component
public class WaitingTimePriorityStrategy implements QuestionPriorityStrategy {

  static final int MAX_POINTS = 40;

  @Override
  public String key() {
    return "waiting";
  }

  @Override
  public int score(Question question, Order order, BigDecimal orderTotalArs, OffsetDateTime now) {
    long hours = Duration.between(question.getCreatedAt(), now).toHours();
    return (int) Math.min(Math.max(hours, 0), MAX_POINTS);
  }
}

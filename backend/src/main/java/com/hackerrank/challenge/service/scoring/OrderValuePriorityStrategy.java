package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.Question;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Order value: 0 points below 50.000 ARS, 10 points from 50.000 ARS, 20 points
 * from 200.000 ARS (total of the order at purchase-time unit prices).
 */
@Component
public class OrderValuePriorityStrategy implements QuestionPriorityStrategy {

  static final BigDecimal MEDIUM_THRESHOLD = new BigDecimal("50000");
  static final BigDecimal HIGH_THRESHOLD = new BigDecimal("200000");
  static final int MEDIUM_POINTS = 10;
  static final int HIGH_POINTS = 20;

  @Override
  public String key() {
    return "orderValue";
  }

  @Override
  public int score(Question question, Order order, BigDecimal orderTotalArs, OffsetDateTime now) {
    if (orderTotalArs.compareTo(HIGH_THRESHOLD) >= 0) {
      return HIGH_POINTS;
    }
    if (orderTotalArs.compareTo(MEDIUM_THRESHOLD) >= 0) {
      return MEDIUM_POINTS;
    }
    return 0;
  }
}

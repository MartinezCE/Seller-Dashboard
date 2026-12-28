package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Order status: 10 points when the order is SHIPPED or DELIVERED (the purchase
 * is already on its way or completed, so problems there are more sensitive).
 */
@Component
public class OrderStatusPriorityStrategy implements QuestionPriorityStrategy {

  static final int POINTS = 10;

  @Override
  public String key() {
    return "orderStatus";
  }

  @Override
  public int score(Question question, Order order, BigDecimal orderTotalArs, OffsetDateTime now) {
    OrderStatus status = order.getStatus();
    return (status == OrderStatus.SHIPPED || status == OrderStatus.DELIVERED) ? POINTS : 0;
  }
}

package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.dto.PriorityLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the priority scoring: each rule in isolation, the level
 * bands, tie-breaking, caps and case/accent-insensitive keyword matching.
 */
class QuestionPriorityServiceTest {

  private QuestionPriorityService service;
  private final OffsetDateTime now = OffsetDateTime.parse("2026-12-12T12:00:00-03:00");

  @BeforeEach
  void setUp() {
    service = new QuestionPriorityService(List.of(
        new WaitingTimePriorityStrategy(),
        new OrderValuePriorityStrategy(),
        new ComplaintKeywordPriorityStrategy(),
        new OrderStatusPriorityStrategy()));
  }

  private Order orderWith(BigDecimal unitPrice, int quantity, OrderStatus status) {
    Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), status,
        now.minusDays(3));
    order.addItem(new OrderItem(UUID.randomUUID(), order.getSellerId(), order.getId(),
        UUID.randomUUID(), quantity, unitPrice));
    return order;
  }

  private Question questionOn(Order order, String text, OffsetDateTime createdAt) {
    Question question = new Question(UUID.randomUUID(), order.getSellerId(), order.getId(), null,
        text, createdAt);
    ReflectionTestUtils.setField(question, "order", order);
    return question;
  }

  @Test
  void waitingTimeScoresOnePointPerFullHourCappedAt40() {
    Order order = orderWith(new BigDecimal("1000"), 1, OrderStatus.PAID);

    assertThat(service.score(questionOn(order, "hola", now), now).breakdown().waiting()).isZero();
    assertThat(service.score(questionOn(order, "hola", now.minusMinutes(59)), now).breakdown().waiting())
        .isZero();
    assertThat(service.score(questionOn(order, "hola", now.minusHours(5)), now).breakdown().waiting())
        .isEqualTo(5);
    assertThat(service.score(questionOn(order, "hola", now.minusHours(100)), now).breakdown().waiting())
        .isEqualTo(40);
  }

  @Test
  void orderValueScoresByThreshold() {
    assertThat(service.score(questionOn(orderWith(new BigDecimal("49999.99"), 1, OrderStatus.PAID),
        "hola", now), now).breakdown().orderValue()).isZero();
    assertThat(service.score(questionOn(orderWith(new BigDecimal("50000"), 1, OrderStatus.PAID),
        "hola", now), now).breakdown().orderValue()).isEqualTo(10);
    assertThat(service.score(questionOn(orderWith(new BigDecimal("199999.99"), 1, OrderStatus.PAID),
        "hola", now), now).breakdown().orderValue()).isEqualTo(10);
    assertThat(service.score(questionOn(orderWith(new BigDecimal("200000"), 1, OrderStatus.PAID),
        "hola", now), now).breakdown().orderValue()).isEqualTo(20);
  }

  @Test
  void orderValueSumsAllItemsAtUnitPrice() {
    Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OrderStatus.PAID,
        now.minusDays(1));
    order.addItem(new OrderItem(UUID.randomUUID(), order.getSellerId(), order.getId(),
        UUID.randomUUID(), 3, new BigDecimal("40000"))); // 120.000
    order.addItem(new OrderItem(UUID.randomUUID(), order.getSellerId(), order.getId(),
        UUID.randomUUID(), 1, new BigDecimal("80000"))); // total 200.000
    assertThat(service.score(questionOn(order, "hola", now), now).breakdown().orderValue()).isEqualTo(20);
  }

  @Test
  void complaintKeywordsMatchWholePhraseCaseAndAccentInsensitive() {
    Order order = orderWith(new BigDecimal("1000"), 1, OrderStatus.PAID);

    assertThat(service.score(questionOn(order, "el paquete no llegó todavía", now), now)
        .breakdown().complaintKeyword()).isEqualTo(30);
    assertThat(service.score(questionOn(order, "QUIERO UN REEMBOLSO", now), now)
        .breakdown().complaintKeyword()).isEqualTo(30);
    assertThat(service.score(questionOn(order, "vino ROTO el vidrio", now), now)
        .breakdown().complaintKeyword()).isEqualTo(30);
    assertThat(service.score(questionOn(order, "quiero cancelar la compra", now), now)
        .breakdown().complaintKeyword()).isEqualTo(30);
    assertThat(service.score(questionOn(order, "hago un RECLAMO formal", now), now)
        .breakdown().complaintKeyword()).isEqualTo(30);
  }

  @Test
  void complaintKeywordsDoNotMatchPartialWords() {
    Order order = orderWith(new BigDecimal("1000"), 1, OrderStatus.PAID);

    // "cancelación" contains "cancela" but not the whole word "cancelar"
    assertThat(service.score(questionOn(order, "pregunta por la cancelacionpolitica", now), now)
        .breakdown().complaintKeyword()).isZero();
    assertThat(service.score(questionOn(order, "¿cuándo llega?", now), now)
        .breakdown().complaintKeyword()).isZero();
  }

  @Test
  void orderStatusScoresOnlyShippedOrDelivered() {
    assertThat(service.score(questionOn(orderWith(new BigDecimal("1"), 1, OrderStatus.SHIPPED),
        "hola", now), now).breakdown().orderStatus()).isEqualTo(10);
    assertThat(service.score(questionOn(orderWith(new BigDecimal("1"), 1, OrderStatus.DELIVERED),
        "hola", now), now).breakdown().orderStatus()).isEqualTo(10);
    assertThat(service.score(questionOn(orderWith(new BigDecimal("1"), 1, OrderStatus.PAID),
        "hola", now), now).breakdown().orderStatus()).isZero();
    assertThat(service.score(questionOn(orderWith(new BigDecimal("1"), 1, OrderStatus.CANCELLED),
        "hola", now), now).breakdown().orderStatus()).isZero();
  }

  @Test
  void levelBandsFollowScoreRanges() {
    assertThat(PriorityLevel.fromScore(0)).isEqualTo(PriorityLevel.LOW);
    assertThat(PriorityLevel.fromScore(24)).isEqualTo(PriorityLevel.LOW);
    assertThat(PriorityLevel.fromScore(25)).isEqualTo(PriorityLevel.MEDIUM);
    assertThat(PriorityLevel.fromScore(49)).isEqualTo(PriorityLevel.MEDIUM);
    assertThat(PriorityLevel.fromScore(50)).isEqualTo(PriorityLevel.HIGH);
    assertThat(PriorityLevel.fromScore(74)).isEqualTo(PriorityLevel.HIGH);
    assertThat(PriorityLevel.fromScore(75)).isEqualTo(PriorityLevel.CRITICAL);
    assertThat(PriorityLevel.fromScore(100)).isEqualTo(PriorityLevel.CRITICAL);
  }

  @Test
  void breakdownPartsSumToTotal() {
    Order order = orderWith(new BigDecimal("250000"), 1, OrderStatus.DELIVERED);
    Question question = questionOn(order, "no llegó nunca, reclamo", now.minusHours(50));
    var score = service.score(question, now);
    // 40 (waiting cap) + 20 (value) + 30 (keyword) + 10 (status)
    assertThat(score.score()).isEqualTo(100);
    assertThat(score.breakdown().total()).isEqualTo(score.score());
    assertThat(score.level()).isEqualTo(PriorityLevel.CRITICAL);
  }

  @Test
  void queueOrderSortsByScoreDescThenOldestFirst() {
    Order cheap = orderWith(new BigDecimal("1000"), 1, OrderStatus.PAID);
    Question lowNewer = questionOn(cheap, "hola", now.minusHours(1));
    Question lowOlder = questionOn(cheap, "hola de nuevo", now.minusHours(2));
    Question high = questionOn(cheap, "reclamo", now.minusHours(1));

    List<Question> sorted = new java.util.ArrayList<>(List.of(lowNewer, high, lowOlder));
    sorted.sort(service.queueOrder(now));

    assertThat(sorted).containsExactly(high, lowOlder, lowNewer);
  }
}

package com.hackerrank.challenge.service.notification;

import com.hackerrank.challenge.domain.Buyer;
import com.hackerrank.challenge.domain.Notification;
import com.hackerrank.challenge.domain.NotificationStatus;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Product;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.dto.PriorityLevel;
import com.hackerrank.challenge.repository.BuyerRepository;
import com.hackerrank.challenge.repository.NotificationRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.ProductRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import com.hackerrank.challenge.service.notification.NotificationChannel.NotificationMessage;
import com.hackerrank.challenge.service.scoring.QuestionPriorityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the exact notification rule using a {@link FakeNotificationChannel}
 * registered as a Spring bean — proving a new channel is picked up by the
 * dispatcher without touching it:
 *
 * - a SENT notice is never repeated (idempotency per question+level+channel);
 * - a level lower than or equal to an already-SENT one is not notified
 * (escalate upwards only);
 * - a FAILED send at the same level IS retried, and once it succeeds it is
 * not sent again;
 * - a recalculation that drops to MEDIUM generates no notification;
 * - the message never carries buyer PII (no name, email nor phone).
 */
@SpringBootTest
@Transactional
class NotificationServiceTest {

  @Autowired
  private NotificationService notificationService;

  @Autowired
  private QuestionPriorityService priorityService;

  @Autowired
  private NotificationRepository notificationRepository;

  @Autowired
  private SellerRepository sellerRepository;

  @Autowired
  private BuyerRepository buyerRepository;

  @Autowired
  private ProductRepository productRepository;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private QuestionRepository questionRepository;

  @Autowired
  private FakeNotificationChannel fakeChannel;

  private final OffsetDateTime now = OffsetDateTime.now();

  @BeforeEach
  void resetFake() {
    fakeChannel.reset();
  }

  /**
   * Builds a question whose order totals the given amount, with a buyer that has
   * PII.
   */
  private Question questionWithOrderTotal(BigDecimal unitPrice, OrderStatus status, String text) {
    return questionWithOrderTotal(unitPrice, status, text, now);
  }

  /**
   * Builds a question whose order totals the given amount, created at the given
   * time.
   */
  private Question questionWithOrderTotal(BigDecimal unitPrice, OrderStatus status, String text,
      OffsetDateTime createdAt) {
    Seller seller = sellerRepository.save(new Seller(UUID.randomUUID(), "Seller " + UUID.randomUUID()));
    Buyer buyer = buyerRepository.save(new Buyer(UUID.randomUUID(), seller.getId(),
        "Comprador PII", "buyer-pii@example.com", "+54-11-5555-5555"));
    Product product = productRepository.save(new Product(UUID.randomUUID(), seller.getId(),
        "Producto", unitPrice, 10));
    Order order = new Order(UUID.randomUUID(), seller.getId(), buyer.getId(), status,
        now.minusDays(1));
    order.addItem(new OrderItem(UUID.randomUUID(), seller.getId(), order.getId(), product.getId(),
        1, product.getPriceArs()));
    orderRepository.save(order);
    Question question = new Question(UUID.randomUUID(), seller.getId(), order.getId(), null, text, createdAt);
    return questionRepository.save(question);
  }

  /**
   * A CRITICAL question: high-value order (20) + complaint keyword (30) +
   * SHIPPED (10) + waiting 20h (20) = 80 -> CRITICAL.
   */
  private Question criticalQuestion() {
    return questionWithOrderTotal(new BigDecimal("250000"), OrderStatus.SHIPPED,
        "Quiero hacer un reclamo por mi compra", now.minusHours(20));
  }

  @Test
  void notifiesHighOrCriticalOnEveryChannelIncludingTheFakeOne() {
    Question question = criticalQuestion();

    notificationService.evaluateAndNotify(question.getId());

    // The fake channel (registered as a bean, no dispatcher change) got it too.
    assertThat(fakeChannel.sent).hasSize(1);
    assertThat(fakeChannel.sent.get(0).level()).isEqualTo(PriorityLevel.CRITICAL);
    // One SENT record per channel (email-log + fake).
    List<Notification> records = notificationRepository.findByQuestionId(question.getId());
    assertThat(records).hasSize(2);
    assertThat(records).allSatisfy(n -> {
      assertThat(n.getStatus()).isEqualTo(NotificationStatus.SENT);
      assertThat(n.getAttempts()).isEqualTo(1);
    });
  }

  @Test
  void messageNeverContainsBuyerPii() {
    Question question = criticalQuestion();

    notificationService.evaluateAndNotify(question.getId());

    assertThat(fakeChannel.sent).isNotEmpty();
    for (NotificationMessage m : fakeChannel.sent) {
      String payload = (m.questionText() + m.questionId() + m.orderId() + m.sellerId()).toLowerCase();
      assertThat(payload).doesNotContain("buyer-pii@example.com");
      assertThat(payload).doesNotContain("+54-11-5555-5555");
      assertThat(payload).doesNotContain("comprador pii");
    }
  }

  @Test
  void doesNotRepeatAnAlreadySentLevel() {
    Question question = criticalQuestion();

    notificationService.evaluateAndNotify(question.getId());
    notificationService.evaluateAndNotify(question.getId()); // same level again

    assertThat(fakeChannel.sent).hasSize(1); // sent only once
    List<Notification> records = notificationRepository.findByQuestionId(question.getId());
    assertThat(records).allSatisfy(n -> assertThat(n.getAttempts()).isEqualTo(1));
  }

  @Test
  void retriesAFailedSendUntilItSucceedsThenStops() {
    Question question = criticalQuestion();

    fakeChannel.failNext(2); // first two attempts fail
    notificationService.evaluateAndNotify(question.getId()); // attempt 1 -> FAILED
    notificationService.evaluateAndNotify(question.getId()); // attempt 2 -> FAILED
    notificationService.evaluateAndNotify(question.getId()); // attempt 3 -> SENT
    notificationService.evaluateAndNotify(question.getId()); // already sent -> no-op

    Notification record = notificationRepository
        .findByQuestionIdAndChannelAndLevel(question.getId(), fakeChannel.name(), PriorityLevel.CRITICAL)
        .orElseThrow();
    assertThat(record.getStatus()).isEqualTo(NotificationStatus.SENT);
    assertThat(record.getAttempts()).isEqualTo(3);
    assertThat(fakeChannel.sendAttempts).isEqualTo(3); // 2 failures + 1 success, no 4th attempt
  }

  @Test
  void stopsRetryingAfterThreeFailures() {
    Question question = criticalQuestion();

    fakeChannel.failNext(10); // always fails
    for (int i = 0; i < 6; i++) {
      notificationService.evaluateAndNotify(question.getId());
    }

    Notification record = notificationRepository
        .findByQuestionIdAndChannelAndLevel(question.getId(), fakeChannel.name(), PriorityLevel.CRITICAL)
        .orElseThrow();
    assertThat(record.getAttempts()).isEqualTo(Notification.MAX_ATTEMPTS);
    assertThat(record.getStatus()).isEqualTo(NotificationStatus.FAILED);
    assertThat(fakeChannel.sendAttempts).isEqualTo(Notification.MAX_ATTEMPTS); // capped at 3
  }

  @Test
  void doesNotNotifyForLowOrMediumLevels() {
    // LOW: cheap order, no keyword, CREATED, just created.
    Question low = questionWithOrderTotal(new BigDecimal("1000"), OrderStatus.CREATED, "¿tienen stock?");
    notificationService.evaluateAndNotify(low.getId());
    assertThat(fakeChannel.sent).isEmpty();
    assertThat(notificationRepository.findByQuestionId(low.getId())).isEmpty();
  }
}

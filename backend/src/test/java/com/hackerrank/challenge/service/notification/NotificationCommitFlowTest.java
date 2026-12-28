package com.hackerrank.challenge.service.notification;

import com.hackerrank.challenge.domain.Buyer;
import com.hackerrank.challenge.domain.Notification;
import com.hackerrank.challenge.domain.NotificationStatus;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Product;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.repository.BuyerRepository;
import com.hackerrank.challenge.repository.NotificationRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.ProductRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real-commit flows (deliberately NOT {@code @Transactional}: a class-level
 * transaction would hide dead-transaction bugs):
 *
 * - the AFTER_COMMIT listener must persist its Notification record;
 * - the scheduled reevaluation must work in the scheduler thread, where there
 *   is no ambient transaction or JPA session.
 */
@SpringBootTest
class NotificationCommitFlowTest {

  @Autowired private PlatformTransactionManager txManager;
  @Autowired private ApplicationEventPublisher eventPublisher;
  @Autowired private QuestionReevaluationService reevaluationService;
  @Autowired private NotificationRepository notificationRepository;
  @Autowired private SellerRepository sellerRepository;
  @Autowired private BuyerRepository buyerRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private OrderRepository orderRepository;
  @Autowired private QuestionRepository questionRepository;
  @Autowired private FakeNotificationChannel fakeChannel;

  private final List<UUID> createdSellerIds = new java.util.ArrayList<>();

  @BeforeEach
  void resetFake() {
    fakeChannel.reset();
  }

  /** This class commits real rows into the shared in-memory DB: remove them. */
  @AfterEach
  void cleanUp() {
    new TransactionTemplate(txManager).executeWithoutResult(status -> {
      for (UUID sellerId : createdSellerIds) {
        notificationRepository.deleteAll(notificationRepository.findAll().stream()
            .filter(n -> n.getSellerId().equals(sellerId)).toList());
        questionRepository.deleteAll(questionRepository.findAll().stream()
            .filter(q -> q.getSellerId().equals(sellerId)).toList());
        orderRepository.deleteAll(orderRepository.findAll().stream()
            .filter(o -> o.getSellerId().equals(sellerId)).toList());
        productRepository.deleteAll(productRepository.findAll().stream()
            .filter(p -> p.getSellerId().equals(sellerId)).toList());
        buyerRepository.deleteAll(buyerRepository.findAll().stream()
            .filter(b -> b.getSellerId().equals(sellerId)).toList());
        sellerRepository.deleteById(sellerId);
      }
    });
    createdSellerIds.clear();
  }

  /** CRITICAL: high-value order (20) + complaint (30) + SHIPPED (10) + 20h waiting (20). */
  private UUID createCriticalQuestionCommitted() {
    OffsetDateTime now = OffsetDateTime.now();
    return new TransactionTemplate(txManager).execute(status -> {
      Seller seller = sellerRepository.save(new Seller(UUID.randomUUID(), "Seller " + UUID.randomUUID()));
      createdSellerIds.add(seller.getId());
      Buyer buyer = buyerRepository.save(new Buyer(UUID.randomUUID(), seller.getId(),
          "Comprador", "c@example.com", null));
      Product product = productRepository.save(new Product(UUID.randomUUID(), seller.getId(),
          "Producto", new BigDecimal("250000"), 10));
      Order order = new Order(UUID.randomUUID(), seller.getId(), buyer.getId(), OrderStatus.SHIPPED,
          now.minusDays(1));
      order.addItem(new OrderItem(UUID.randomUUID(), seller.getId(), order.getId(), product.getId(),
          1, product.getPriceArs()));
      orderRepository.save(order);
      Question q = questionRepository.save(new Question(UUID.randomUUID(), seller.getId(), order.getId(),
          null, "Quiero hacer un reclamo", now.minusHours(20)));
      return q.getId();
    });
  }

  @Test
  void afterCommitListenerPersistsTheNotificationRecord() {
    UUID questionId = createCriticalQuestionCommitted();

    new TransactionTemplate(txManager).executeWithoutResult(status ->
        eventPublisher.publishEvent(new QuestionEscalatedEvent(questionId, UUID.randomUUID())));

    List<Notification> saved = notificationRepository.findByQuestionId(questionId);
    assertThat(saved).extracting(Notification::getStatus).contains(NotificationStatus.SENT);
  }

  @Test
  void scheduledReevaluationNotifiesWithoutAmbientTransaction() {
    UUID questionId = createCriticalQuestionCommitted();

    reevaluationService.reevaluateOpenQuestions();

    List<Notification> saved = notificationRepository.findByQuestionId(questionId);
    assertThat(saved).extracting(Notification::getStatus).contains(NotificationStatus.SENT);
  }
}

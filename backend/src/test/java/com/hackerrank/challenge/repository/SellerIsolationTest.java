package com.hackerrank.challenge.repository;

import com.hackerrank.challenge.domain.Buyer;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Product;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.Seller;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the schema-level multi-tenancy convention: relationships between
 * business
 * tables use composite keys that include seller_id, so the database itself
 * rejects
 * mixing rows from two different sellers. Runs against the Flyway-migrated
 * schema
 * (not the Hibernate-generated one) so the composite FKs are the real ones.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SellerIsolationTest {

  @Autowired
  private SellerRepository sellerRepository;
  @Autowired
  private BuyerRepository buyerRepository;
  @Autowired
  private ProductRepository productRepository;
  @Autowired
  private OrderRepository orderRepository;
  @Autowired
  private OrderItemRepository orderItemRepository;
  @Autowired
  private QuestionRepository questionRepository;

  private Seller sellerA;
  private Seller sellerB;
  private Buyer buyerA;
  private Buyer buyerB;
  private Product productA;

  @BeforeEach
  void setUp() {
    sellerA = sellerRepository.save(new Seller(UUID.randomUUID(), "Seller A"));
    sellerB = sellerRepository.save(new Seller(UUID.randomUUID(), "Seller B"));
    buyerA = buyerRepository.save(new Buyer(UUID.randomUUID(), sellerA.getId(), "Buyer A", null, null));
    buyerB = buyerRepository.save(new Buyer(UUID.randomUUID(), sellerB.getId(), "Buyer B", null, null));
    productA = productRepository.save(new Product(
        UUID.randomUUID(), sellerA.getId(), "Product A", new BigDecimal("1000.00"), 10));
  }

  @Test
  void orderCannotReferenceBuyerFromAnotherSeller() {
    Order crossSeller = new Order(
        UUID.randomUUID(), sellerA.getId(), buyerB.getId(),
        OrderStatus.CREATED, OffsetDateTime.now());

    assertThatThrownBy(() -> orderRepository.saveAndFlush(crossSeller))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void orderItemCannotReferenceProductFromAnotherSeller() {
    Order order = new Order(
        UUID.randomUUID(), sellerA.getId(), buyerA.getId(),
        OrderStatus.CREATED, OffsetDateTime.now());
    Product productB = productRepository.save(new Product(
        UUID.randomUUID(), sellerB.getId(), "Product B", new BigDecimal("500.00"), 5));

    order.addItem(new OrderItem(
        UUID.randomUUID(), sellerA.getId(), order.getId(), productB.getId(),
        1, productB.getPriceArs()));

    assertThatThrownBy(() -> orderRepository.saveAndFlush(order))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void orderItemCannotReferenceOrderFromAnotherSeller() {
    Order orderB = new Order(
        UUID.randomUUID(), sellerB.getId(), buyerB.getId(),
        OrderStatus.CREATED, OffsetDateTime.now());
    orderRepository.saveAndFlush(orderB);

    OrderItem crossItem = new OrderItem(
        UUID.randomUUID(), sellerA.getId(), orderB.getId(), productA.getId(),
        1, productA.getPriceArs());

    assertThatThrownBy(() -> orderItemRepository.saveAndFlush(crossItem))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void questionCannotReferenceOrderItemFromAnotherOrder() {
    Order order1 = new Order(
        UUID.randomUUID(), sellerA.getId(), buyerA.getId(),
        OrderStatus.PAID, OffsetDateTime.now());
    order1.addItem(new OrderItem(
        UUID.randomUUID(), sellerA.getId(), order1.getId(), productA.getId(),
        1, productA.getPriceArs()));
    orderRepository.saveAndFlush(order1);
    OrderItem itemOfOrder1 = order1.getItems().get(0);

    Order order2 = new Order(
        UUID.randomUUID(), sellerA.getId(), buyerA.getId(),
        OrderStatus.SHIPPED, OffsetDateTime.now());
    orderRepository.saveAndFlush(order2);

    Question crossOrderQuestion = new Question(
        UUID.randomUUID(), sellerA.getId(), order2.getId(), itemOfOrder1.getId(),
        "¿Cuándo llega?", OffsetDateTime.now());

    assertThatThrownBy(() -> questionRepository.saveAndFlush(crossOrderQuestion))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void sameSellerRelationshipsAreAccepted() {
    Order order = new Order(
        UUID.randomUUID(), sellerA.getId(), buyerA.getId(),
        OrderStatus.PAID, OffsetDateTime.now());
    order.addItem(new OrderItem(
        UUID.randomUUID(), sellerA.getId(), order.getId(), productA.getId(),
        2, productA.getPriceArs()));

    Order saved = orderRepository.saveAndFlush(order);

    Order found = orderRepository.findById(saved.getId()).orElseThrow();
    assertThat(found.getItems()).hasSize(1);
    assertThat(found.getStatus()).isEqualTo(OrderStatus.PAID);
  }
}

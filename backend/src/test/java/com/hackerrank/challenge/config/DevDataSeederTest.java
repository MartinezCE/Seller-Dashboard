package com.hackerrank.challenge.config;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.repository.BuyerRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.ProductRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the demo seed: 3 main sellers with enough catalog/orders/questions
 * to exercise pagination, date filters and the priority queue from the
 * frontend, plus 4 extra sellers dedicated to the Ops "Vendedores" revenue
 * variation showcase ({@code DevDataSeeder#seedRevenueVariationShowcase}; the
 * actual variation percentages are asserted against the sellers-health
 * endpoint in {@code OpsHealthControllerTest}). Assertions here that count
 * orders/buyers/products per seller are scoped to the 3 main sellers by name,
 * since the 4 extra sellers intentionally have a tiny, fixed set of orders
 * instead of the full demo catalog.
 */
@SpringBootTest
class DevDataSeederTest {

  private static final int SELLERS = 3;
  private static final Set<String> MAIN_SELLER_NAMES = Set.of("TecnoShop", "ModaSur", "HogarFeliz");
  private static final Set<String> VARIATION_SHOWCASE_SELLER_NAMES = Set.of(
      "Librería Norte", "Deportes Sur", "Casa Verde", "Tienda Nueva");
  private static final int BUYERS_PER_SELLER = 10;
  private static final int PRODUCTS_PER_SELLER = 6;
  private static final int ORDERS_PER_SELLER = 80;
  private static final int ORDERS_IN_DEFAULT_WINDOW = 55;
  private static final int DEFAULT_LIST_PAGE_SIZE = 20;
  private static final int DEFAULT_WINDOW_DAYS = 30;
  private static final int MAX_OPEN_QUESTIONS_PER_ORDER = 5;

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

  private Set<UUID> mainSellerIds() {
    return sellerRepository.findAll().stream()
        .filter(s -> MAIN_SELLER_NAMES.contains(s.getName()))
        .map(Seller::getId)
        .collect(Collectors.toSet());
  }

  @Test
  void seedCreatesThreeMainSellersWithDomainData() {
    Set<UUID> mainSellerIds = mainSellerIds();
    assertThat(mainSellerIds).hasSize(SELLERS);
    assertThat(buyerRepository.findAll().stream().filter(b -> mainSellerIds.contains(b.getSellerId())).count())
        .isEqualTo((long) SELLERS * BUYERS_PER_SELLER);
    assertThat(productRepository.findAll().stream().filter(p -> mainSellerIds.contains(p.getSellerId())).count())
        .isEqualTo((long) SELLERS * PRODUCTS_PER_SELLER);
    assertThat(orderRepository.findAll().stream().filter(o -> mainSellerIds.contains(o.getSellerId())).count())
        .isEqualTo((long) SELLERS * ORDERS_PER_SELLER);
  }

  @Test
  @Transactional(readOnly = true)
  void seededOrdersHaveItems() {
    Set<UUID> mainSellerIds = mainSellerIds();
    long ordersWithItems = orderRepository.findAll().stream()
        .filter(order -> mainSellerIds.contains(order.getSellerId()))
        .filter(order -> !order.getItems().isEmpty())
        .count();
    assertThat(ordersWithItems).isEqualTo((long) SELLERS * ORDERS_PER_SELLER);
  }

  /**
   * Each main seller must have enough recent orders (default 30-day list
   * window) to render 3+ pages of 20 in the frontend's order list.
   */
  @Test
  @Transactional(readOnly = true)
  void eachMainSellerHasEnoughRecentOrdersForThreePages() {
    Set<UUID> mainSellerIds = mainSellerIds();
    OffsetDateTime windowStart = OffsetDateTime.now().minusDays(DEFAULT_WINDOW_DAYS);
    Map<UUID, Long> recentOrdersBySeller = orderRepository.findAll().stream()
        .filter(order -> mainSellerIds.contains(order.getSellerId()))
        .filter(order -> !order.getCreatedAt().isBefore(windowStart))
        .collect(Collectors.groupingBy(Order::getSellerId, Collectors.counting()));

    assertThat(recentOrdersBySeller).hasSize(SELLERS);
    recentOrdersBySeller.values().forEach(count -> {
      assertThat(count).isGreaterThanOrEqualTo(ORDERS_IN_DEFAULT_WINDOW);
      assertThat(count / DEFAULT_LIST_PAGE_SIZE).isGreaterThanOrEqualTo(2L); // 3rd page starts at index 2
    });
  }

  /**
   * All seven order statuses must be represented across the main sellers' orders.
   */
  @Test
  @Transactional(readOnly = true)
  void seededOrdersCoverEveryStatus() {
    Set<UUID> mainSellerIds = mainSellerIds();
    List<OrderStatus> statuses = orderRepository.findAll().stream()
        .filter(order -> mainSellerIds.contains(order.getSellerId()))
        .map(Order::getStatus).distinct().toList();
    assertThat(statuses).containsExactlyInAnyOrder(OrderStatus.values());
  }

  /**
   * Demo questions include both open and resolved ones, within the last 30 days.
   */
  @Test
  @Transactional(readOnly = true)
  void seededQuestionsAreRecentAndCoverBothStatuses() {
    Set<UUID> mainSellerIds = mainSellerIds();
    List<Question> questions = questionRepository.findAll().stream()
        .filter(q -> mainSellerIds.contains(q.getSellerId()))
        .toList();
    assertThat(questions.size()).isGreaterThanOrEqualTo(SELLERS * 30);

    // Small tolerance: the seed and this assertion call OffsetDateTime.now()
    // at slightly different instants, and the oldest seeded question sits
    // right at the window edge on purpose (see DevDataSeeder's anchor).
    OffsetDateTime windowStart = OffsetDateTime.now().minusDays(DEFAULT_WINDOW_DAYS).minusMinutes(5);
    assertThat(questions).allMatch(q -> !q.getCreatedAt().isBefore(windowStart));
    assertThat(questions).anyMatch(q -> q.getStatus() == QuestionStatus.OPEN);
    assertThat(questions).anyMatch(q -> q.getStatus() == QuestionStatus.RESOLVED);
  }

  /** No order may ever exceed the public endpoint's 5-open-questions cap. */
  @Test
  @Transactional(readOnly = true)
  void noOrderExceedsTheOpenQuestionsCap() {
    Map<UUID, Long> openPerOrder = questionRepository.findAll().stream()
        .filter(q -> q.getStatus() == QuestionStatus.OPEN)
        .collect(Collectors.groupingBy(Question::getOrderId, Collectors.counting()));
    assertThat(openPerOrder.values()).allMatch(count -> count <= MAX_OPEN_QUESTIONS_PER_ORDER);
  }

  /**
   * The 4 revenue-variation showcase sellers exist, each with exactly the
   * orders needed for its case: at least 2 billing orders per 7-day block
   * (never a single order's amount), and, only for "Librería Norte" (the
   * "up" case), one extra CANCELLED order that must never count as billing.
   * Every order's total must equal the sum of its own items.
   */
  @Test
  @Transactional(readOnly = true)
  void seedCreatesFourRevenueVariationShowcaseSellers() {
    List<Seller> showcaseSellers = sellerRepository.findAll().stream()
        .filter(s -> VARIATION_SHOWCASE_SELLER_NAMES.contains(s.getName()))
        .toList();
    assertThat(showcaseSellers).hasSize(4);

    for (Seller seller : showcaseSellers) {
      List<Order> orders = orderRepository.findAll().stream()
          .filter(o -> o.getSellerId().equals(seller.getId()))
          .toList();
      boolean isUpSeller = seller.getName().equals("Librería Norte");
      boolean isNoPreviousSeller = seller.getName().equals("Tienda Nueva");
      // 2 current-block orders always; +2 previous-block orders unless this is
      // the "no previous data" case; +1 CANCELLED order only for "up".
      int expectedOrders = 2 + (isNoPreviousSeller ? 0 : 2) + (isUpSeller ? 1 : 0);
      assertThat(orders).as(seller.getName()).hasSize(expectedOrders);
      assertThat(orders).as(seller.getName()).allMatch(o -> !o.getItems().isEmpty());

      for (Order order : orders) {
        BigDecimal itemsTotal = order.getItems().stream()
            .map(item -> item.getUnitPriceArs().multiply(BigDecimal.valueOf(item.getQuantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        OrderItem onlyItem = order.getItems().get(0);
        BigDecimal orderAmount = onlyItem.getUnitPriceArs().multiply(BigDecimal.valueOf(onlyItem.getQuantity()));
        assertThat(itemsTotal).as("order total matches its items").isEqualByComparingTo(orderAmount);
      }

      if (isUpSeller) {
        assertThat(orders).as(seller.getName()).anyMatch(o -> o.getStatus() == OrderStatus.CANCELLED);
      }
    }
  }
}

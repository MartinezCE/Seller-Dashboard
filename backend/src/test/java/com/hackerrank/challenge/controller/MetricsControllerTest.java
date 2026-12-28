package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.config.CacheConfig;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.repository.BuyerRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.ProductRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import com.hackerrank.challenge.service.BuyerQuestionRateLimiter;
import com.hackerrank.challenge.service.LoginRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for the seller metrics endpoints: revenue buckets (current
 * vs previous week, % variation, 6-week series, null variation when the
 * previous week billed 0), the 5-minute Caffeine cache (staleness tolerated,
 * timestamp exposed), live question metrics (unresolved/urgent/oldest age/avg
 * response time), 401 without a token, 403 for Ops and per-seller isolation.
 *
 * Every test is transactional (rolled back) and seeds its own business data:
 * the class shares the Spring context with the other suites and must not
 * depend on, nor pollute, the demo seed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MetricsControllerTest {

  private static final String SELLER_A_EMAIL = "tecnoshop@demo.test";
  private static final String SELLER_B_EMAIL = "modasur@demo.test";
  private static final String OPS_EMAIL = "ops@demo.test";
  private static final String DEMO_PASSWORD = "demo1234";
  private static final String MOCK_IP = "127.0.0.1";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private com.hackerrank.challenge.repository.NotificationRepository notificationRepository;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private QuestionRepository questionRepository;

  @Autowired
  private SellerRepository sellerRepository;

  @Autowired
  private BuyerRepository buyerRepository;

  @Autowired
  private ProductRepository productRepository;

  @Autowired
  private CacheManager cacheManager;

  @Autowired
  private LoginRateLimiter loginRateLimiter;

  @Autowired
  private BuyerQuestionRateLimiter buyerRateLimiter;

  private UUID sellerAId;
  private UUID sellerBId;

  @BeforeEach
  void resetState() {
    loginRateLimiter.reset(SELLER_A_EMAIL + "|" + MOCK_IP);
    loginRateLimiter.reset(SELLER_B_EMAIL + "|" + MOCK_IP);
    loginRateLimiter.reset(OPS_EMAIL + "|" + MOCK_IP);
    buyerRateLimiter.reset(MOCK_IP);
    cacheManager.getCache(CacheConfig.REVENUE_METRICS_CACHE).clear();
    sellerAId = sellerIdOf(SELLER_A_EMAIL);
    sellerBId = sellerIdOf(SELLER_B_EMAIL);
    // Self-contained dataset per test, rolled back at the end.
    notificationRepository.deleteAll();
    questionRepository.deleteAll();
    orderRepository.deleteAll();
  }

  private UUID sellerIdOf(String email) {
    String localPart = email.substring(0, email.indexOf('@'));
    return sellerRepository.findAll().stream()
        .filter(s -> s.getName().toLowerCase().replaceAll("[^a-z0-9]+", "").equals(localPart))
        .findFirst().orElseThrow().getId();
  }

  private String login(String email) throws Exception {
    MvcResult result = mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + email + "\",\"password\":\"" + DEMO_PASSWORD + "\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    return result.getResponse().getContentAsString()
        .replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
  }

  /**
   * Creates an order with a single item that references a real product of the
   * seller (the FK is composite: product_id + seller_id).
   */
  private Order addOrder(UUID sellerId, OrderStatus status, OffsetDateTime createdAt,
      BigDecimal unitPrice, int quantity) {
    UUID buyerId = buyerRepository.findAll().stream()
        .filter(b -> b.getSellerId().equals(sellerId))
        .findFirst().orElseThrow().getId();
    UUID productId = productRepository.findAll().stream()
        .filter(p -> p.getSellerId().equals(sellerId))
        .findFirst().orElseThrow().getId();
    Order order = new Order(UUID.randomUUID(), sellerId, buyerId, status, createdAt);
    order.addItem(new OrderItem(UUID.randomUUID(), sellerId, order.getId(),
        productId, quantity, unitPrice));
    return orderRepository.save(order);
  }

  @Test
  void revenueMetricsReturnsWeeklyBucketsVariationAndSeries() throws Exception {
    String token = login(SELLER_A_EMAIL);
    OffsetDateTime now = OffsetDateTime.now();
    // Current week: 2 billing orders (PAID 100x1, DELIVERED 200x1) = 300.
    addOrder(sellerAId, OrderStatus.PAID, now.minusDays(1), new BigDecimal("100.00"), 1);
    addOrder(sellerAId, OrderStatus.DELIVERED, now.minusDays(2), new BigDecimal("200.00"), 1);
    // CREATED does not count as billing.
    addOrder(sellerAId, OrderStatus.CREATED, now.minusDays(1), new BigDecimal("9999.00"), 1);
    // Previous week: 100.
    addOrder(sellerAId, OrderStatus.SHIPPED, now.minusDays(8), new BigDecimal("100.00"), 1);

    mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentWeekRevenueArs").value(closeTo(300.0, 0.01)))
        .andExpect(jsonPath("$.currentWeekOrderCount").value(2))
        .andExpect(jsonPath("$.previousWeekRevenueArs").value(closeTo(100.0, 0.01)))
        .andExpect(jsonPath("$.previousWeekOrderCount").value(1))
        .andExpect(jsonPath("$.variationPercentage").value(closeTo(200.0, 0.01)))
        .andExpect(jsonPath("$.calculatedAt").isString())
        .andExpect(jsonPath("$.weeklySeries", hasSize(6)))
        .andExpect(jsonPath("$.weeklySeries[5].orderCount").value(2))
        .andExpect(jsonPath("$.weeklySeries[4].orderCount").value(1));
  }

  @Test
  void revenueVariationIsNullWhenPreviousWeekIsZero() throws Exception {
    String token = login(SELLER_A_EMAIL);
    addOrder(sellerAId, OrderStatus.PAID, OffsetDateTime.now().minusDays(1),
        new BigDecimal("50.00"), 1);

    mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentWeekOrderCount").value(1))
        .andExpect(jsonPath("$.previousWeekOrderCount").value(0))
        .andExpect(jsonPath("$.variationPercentage").doesNotExist());
  }

  @Test
  void revenueMetricsIsCachedPerSellerForFiveMinutes() throws Exception {
    String token = login(SELLER_A_EMAIL);

    MvcResult first = mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andReturn();
    int firstCount = com.jayway.jsonpath.JsonPath.read(
        first.getResponse().getContentAsString(), "$.currentWeekOrderCount");

    // A new billing order does not show up while the cached entry is alive.
    addOrder(sellerAId, OrderStatus.PAID, OffsetDateTime.now(), new BigDecimal("10.00"), 1);
    mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentWeekOrderCount").value(firstCount));

    // After eviction the fresh value appears.
    cacheManager.getCache(CacheConfig.REVENUE_METRICS_CACHE).clear();
    mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentWeekOrderCount").value(firstCount + 1));
  }

  @Test
  void questionMetricsIsLiveAndCountsUrgentFromScore() throws Exception {
    String token = login(SELLER_A_EMAIL);
    // One high-value DELIVERED order with an old open complaint question:
    // waiting (>=48h -> 40) + keyword (30) + order value (>=200k -> 20) +
    // status DELIVERED (10) = 100 -> CRITICAL. Plus one answered question.
    Order order = addOrder(sellerAId, OrderStatus.DELIVERED, OffsetDateTime.now().minusDays(3),
        new BigDecimal("250000.00"), 1);
    questionRepository.save(new Question(UUID.randomUUID(), sellerAId, order.getId(), null,
        "Mi pedido no llegó, quiero un reembolso ya.", OffsetDateTime.now().minusDays(2)));
    Question answered = new Question(UUID.randomUUID(), sellerAId, order.getId(), null,
        "¿Puedo cambiar la dirección?", OffsetDateTime.now().minusHours(5));
    answered.resolveWithAnswer("Listo, ya quedó actualizada.", OffsetDateTime.now().minusHours(4));
    questionRepository.save(answered);

    // Live metrics (no cache): exactly 1 unresolved and it is urgent.
    mockMvc.perform(get("/api/metrics/questions")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.unresolvedCount").value(1))
        .andExpect(jsonPath("$.urgentCount").value(greaterThanOrEqualTo(1)))
        .andExpect(jsonPath("$.oldestUnresolvedAt").isString())
        .andExpect(jsonPath("$.oldestUnresolvedAgeHours").isNumber())
        .andExpect(jsonPath("$.averageResponseTimeSeconds").value(greaterThanOrEqualTo(3500.0)))
        .andExpect(jsonPath("$.windowDays").value(30))
        .andExpect(jsonPath("$.calculatedAt").isString());
  }

  @Test
  void metricsRequireAuthentication() throws Exception {
    mockMvc.perform(get("/api/metrics/revenue"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/metrics/questions"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void opsTokenGets403OnSellerMetrics() throws Exception {
    String opsToken = login(OPS_EMAIL);
    mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/metrics/questions")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isForbidden());
  }

  @Test
  void metricsAreIsolatedBetweenSellers() throws Exception {
    String tokenA = login(SELLER_A_EMAIL);
    String tokenB = login(SELLER_B_EMAIL);
    OffsetDateTime now = OffsetDateTime.now();

    // Seller A bills 111 this week; seller B bills 222.
    addOrder(sellerAId, OrderStatus.PAID, now, new BigDecimal("111.00"), 1);
    addOrder(sellerBId, OrderStatus.PAID, now, new BigDecimal("222.00"), 1);

    // Each seller only sees its own billing total in the current-week bucket.
    mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentWeekRevenueArs").value(closeTo(111.0, 0.01)));
    mockMvc.perform(get("/api/metrics/revenue")
        .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentWeekRevenueArs").value(closeTo(222.0, 0.01)));
  }
}

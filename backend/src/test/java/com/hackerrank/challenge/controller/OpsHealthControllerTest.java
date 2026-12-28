package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.config.CacheConfig;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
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
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for the Ops sellers health view and the Actuator metrics
 * restriction (Hito 7): one row per seller with a live 30-day summary
 * (billing, open/urgent questions, oldest backlog age, failed notifications),
 * Ops-only access (401 without a token, 403 for a seller token), and
 * /actuator/metrics restricted to the Ops role.
 *
 * Every test is transactional (rolled back) and seeds its own business data,
 * like the other suites: the shared Spring context must not depend on, nor
 * pollute, the demo seed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OpsHealthControllerTest {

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

    /** Single-item order with a real product of the seller (composite FK). */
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
    void sellersHealthReturnsOneRowPerSellerWithLiveSummary() throws Exception {
        String opsToken = login(OPS_EMAIL);
        OffsetDateTime now = OffsetDateTime.now();

        // Seller A: 2 billing orders (300 + 100) and 1 non-billing (CREATED, ignored).
        addOrder(sellerAId, OrderStatus.PAID, now.minusDays(1), new BigDecimal("300.00"), 1);
        addOrder(sellerAId, OrderStatus.DELIVERED, now.minusDays(3), new BigDecimal("100.00"), 1);
        addOrder(sellerAId, OrderStatus.CREATED, now.minusDays(1), new BigDecimal("9999.00"), 1);
        // Seller B: 1 billing order of 50; older than the window is ignored.
        addOrder(sellerBId, OrderStatus.SHIPPED, now.minusDays(2), new BigDecimal("50.00"), 1);
        addOrder(sellerBId, OrderStatus.PAID, now.minusDays(31), new BigDecimal("777.00"), 1);

        // Seller A: one open complaint on a high-value DELIVERED order (urgent,
        // ~40 waiting + 30 keyword + 20 value + 10 status) and one low-priority open.
        Order orderA = addOrder(sellerAId, OrderStatus.DELIVERED, now.minusDays(2),
                new BigDecimal("250000.00"), 1);
        questionRepository.save(new Question(UUID.randomUUID(), sellerAId, orderA.getId(), null,
                "Mi pedido no llegó, quiero un reembolso ya.", now.minusHours(50)));
        Order orderA2 = addOrder(sellerAId, OrderStatus.PAID, now.minusHours(10),
                new BigDecimal("1000.00"), 1);
        questionRepository.save(new Question(UUID.randomUUID(), sellerAId, orderA2.getId(), null,
                "¿Tienen stock del color azul?", now.minusHours(5)));
        // Seller B: one resolved question (not counted as open).
        Order orderB = addOrder(sellerBId, OrderStatus.DELIVERED, now.minusDays(1),
                new BigDecimal("600.00"), 1);
        Question answered = new Question(UUID.randomUUID(), sellerBId, orderB.getId(), null,
                "¿Cuánto tarda el envío?", now.minusHours(20));
        answered.resolveWithAnswer("Dos días hábiles.", now.minusHours(19));
        questionRepository.save(answered);

        mockMvc.perform(get("/api/ops/sellers/health")
                .header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk())
                // 3 main demo sellers + 4 revenue-variation showcase sellers (see
                // DevDataSeeder#seedRevenueVariationShowcase).
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[*].sellerId", everyItem(notNullValue())))
                .andExpect(jsonPath("$[*].sellerName", everyItem(notNullValue())))
                .andExpect(jsonPath("$[*].calculatedAt", everyItem(notNullValue())))
                // Row of seller A: 4 billing orders in the window (the CREATED one is
                // not billing).
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].ordersLast30Days")
                        .value(everyItem(is(4))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].openQuestions")
                        .value(everyItem(is(2))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].urgentOpenQuestions")
                        .value(everyItem(is(1))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].oldestOpenQuestionAgeHours")
                        .value(everyItem(greaterThanOrEqualTo(49))))
                // 300 + 100 + 250000 + 1000 (the CREATED 9999 is not billing).
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].billedRevenueLast30DaysArs")
                        .value(everyItem(closeTo(251400.0, 0.01))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].failedNotifications")
                        .value(everyItem(greaterThanOrEqualTo(0))))
                // Row of seller B: the 31-day-old order is out of the window.
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerBId + "')].ordersLast30Days")
                        .value(everyItem(is(2))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerBId + "')].openQuestions")
                        .value(everyItem(is(0))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerBId + "')].urgentOpenQuestions")
                        .value(everyItem(is(0))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerBId + "')].billedRevenueLast30DaysArs")
                        .value(everyItem(closeTo(650.0, 0.01))));
    }

    @Test
    void sellersHealthRevenueVariationComparesCurrentVsPrevious7DayBlock() throws Exception {
        String opsToken = login(OPS_EMAIL);
        OffsetDateTime now = OffsetDateTime.now();

        // Seller A: previous block (days 8-13 ago) bills 100, current block
        // (days 0-6 ago) bills 150 -> +50% increase.
        addOrder(sellerAId, OrderStatus.PAID, now.minusDays(10), new BigDecimal("100.00"), 1);
        addOrder(sellerAId, OrderStatus.PAID, now.minusDays(2), new BigDecimal("150.00"), 1);

        // Seller B: previous block bills 200, current block bills 100 -> -50% decrease.
        addOrder(sellerBId, OrderStatus.DELIVERED, now.minusDays(9), new BigDecimal("200.00"), 1);
        addOrder(sellerBId, OrderStatus.DELIVERED, now.minusDays(1), new BigDecimal("100.00"), 1);

        mockMvc.perform(get("/api/ops/sellers/health")
                .header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].revenueVariationPercentage")
                        .value(everyItem(closeTo(50.0, 0.01))))
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerBId + "')].revenueVariationPercentage")
                        .value(everyItem(closeTo(-50.0, 0.01))));
    }

    @Test
    void sellersHealthRevenueVariationIsZeroWhenBothBlocksBillTheSame() throws Exception {
        String opsToken = login(OPS_EMAIL);
        OffsetDateTime now = OffsetDateTime.now();

        addOrder(sellerAId, OrderStatus.PAID, now.minusDays(9), new BigDecimal("100.00"), 1);
        addOrder(sellerAId, OrderStatus.PAID, now.minusDays(2), new BigDecimal("100.00"), 1);

        mockMvc.perform(get("/api/ops/sellers/health")
                .header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].revenueVariationPercentage")
                        .value(everyItem(closeTo(0.0, 0.01))));
    }

    @Test
    void sellersHealthRevenueVariationIsNullWhenPreviousBlockBilledZero() throws Exception {
        String opsToken = login(OPS_EMAIL);
        OffsetDateTime now = OffsetDateTime.now();

        // Only current-block billing; nothing in the previous 7-day block.
        addOrder(sellerAId, OrderStatus.PAID, now.minusDays(1), new BigDecimal("500.00"), 1);

        mockMvc.perform(get("/api/ops/sellers/health")
                .header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sellerId == '" + sellerAId + "')].revenueVariationPercentage")
                        .value(everyItem(is(nullValue()))));
    }

    @Test
    void sellersHealthIsEmptyOfOrdersAndQuestionsWhenNothingHappened() throws Exception {
        String opsToken = login(OPS_EMAIL);
        mockMvc.perform(get("/api/ops/sellers/health")
                .header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk())
                // This test's own @BeforeEach already deleted every order (including
                // the revenue-variation showcase sellers'), rolled back after the test:
                // all 7 sellers (3 main + 4 showcase) must show zero activity here.
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[*].ordersLast30Days", everyItem(is(0))))
                .andExpect(jsonPath("$[*].openQuestions", everyItem(is(0))))
                .andExpect(jsonPath("$[*].urgentOpenQuestions", everyItem(is(0))))
                // COALESCE(SUM(...)) may serialize 0 as an integer node: compare numerically.
                .andExpect(jsonPath("$[*].billedRevenueLast30DaysArs", everyItem(is(0))))
                .andExpect(jsonPath("$[*].revenueVariationPercentage", everyItem(is(nullValue()))));
    }

    @Test
    void sellersHealthRequiresOpsRole() throws Exception {
        mockMvc.perform(get("/api/ops/sellers/health"))
                .andExpect(status().isUnauthorized());

        String sellerToken = login(SELLER_A_EMAIL);
        mockMvc.perform(get("/api/ops/sellers/health")
                .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void actuatorMetricsIsRestrictedToOpsRole() throws Exception {
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        String sellerToken = login(SELLER_A_EMAIL);
        mockMvc.perform(get("/actuator/metrics")
                .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isForbidden());

        String opsToken = login(OPS_EMAIL);
        mockMvc.perform(get("/actuator/metrics")
                .header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names").isArray());
    }

    @Test
    void actuatorHealthStaysPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}

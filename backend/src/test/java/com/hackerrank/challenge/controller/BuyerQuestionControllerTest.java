package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.repository.OrderItemRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.service.BuyerQuestionRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for the public buyer endpoint: 413 on oversized bodies,
 * 429 on IP rate limit, 409 on duplicate open question, 429 on the 5-open cap,
 * 400 on an item from another order, and a concurrency test proving the
 * pessimistic lock serializes creations so the cap is never exceeded.
 *
 * Each test uses a distinct client IP (derived from the test name) so the
 * shared in-memory rate limiter never leaks attempts between tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BuyerQuestionControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private OrderItemRepository orderItemRepository;

  @Autowired
  private QuestionRepository questionRepository;

  @Autowired
  private BuyerQuestionRateLimiter rateLimiter;

  private String testIp;

  @BeforeEach
  void assignUniqueIp(TestInfo testInfo) {
    // Deterministic, unique per test method: avoids collisions in the shared
    // rate limiter regardless of execution order.
    testIp = "192.0.2." + (Math.abs(testInfo.getTestMethod().orElseThrow().hashCode()) % 250 + 1);
    rateLimiter.reset(testIp);
  }

  private RequestPostProcessor remoteAddr(String ip) {
    return request -> {
      request.setRemoteAddr(ip);
      return request;
    };
  }

  private Order anyOrder() {
    return orderRepository.findAll().stream()
        .filter(o -> questionRepository.countByOrderIdAndStatus(o.getId(), QuestionStatus.OPEN) < 5)
        .findFirst().orElseThrow();
  }

  private String bodyFor(String text) {
    return "{\"text\":\"" + text + "\"}";
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void createsQuestionAndReturnsMinimalResponseWithoutOrderData() throws Exception {
    Order order = anyOrder();
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content(bodyFor("¿Tienen stock en color negro?")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").exists())
        .andExpect(jsonPath("$.status").value("OPEN"))
        .andExpect(jsonPath("$.createdAt").exists())
        .andExpect(jsonPath("$.orderId").doesNotExist())
        .andExpect(jsonPath("$.buyerName").doesNotExist())
        .andExpect(jsonPath("$.totalArs").doesNotExist());
  }

  @Test
  void rejectsBodyOver16KbWith413() throws Exception {
    Order order = anyOrder();
    String hugeText = "x".repeat(17 * 1024);
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content(bodyFor(hugeText).getBytes(StandardCharsets.UTF_8)))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath("$.status").value(413));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void rejectsEleventhAttemptWithinAMinuteWith429() throws Exception {
    Order order = anyOrder();
    for (int i = 0; i < 10; i++) {
      mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
          .with(remoteAddr(testIp))
          .contentType(MediaType.APPLICATION_JSON)
          .content(bodyFor("pregunta número " + i)));
    }
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content(bodyFor("pregunta de más")))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.status").value(429));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void rejectsDuplicateOpenQuestionWith409() throws Exception {
    Order order = anyOrder();
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content(bodyFor("  ¿Hay garantía?  ")))
        .andExpect(status().isCreated());
    // Same text modulo case/whitespace -> duplicate
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content(bodyFor("¿hay garantía?")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409));
  }

  @Test
  void rejectsItemFromAnotherOrderWith400() throws Exception {
    Order order = anyOrder();
    OrderItem itemFromAnotherOrder = orderItemRepository.findAll().stream()
        .filter(i -> !i.getOrderId().equals(order.getId()))
        .findFirst().orElseThrow();
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"orderItemId\":\"" + itemFromAnotherOrder.getId()
            + "\",\"text\":\"¿Ese ítem es correcto?\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400));
  }

  @Test
  void rejectsControlCharactersWith400() throws Exception {
    Order order = anyOrder();
    // BEL must be JSON-escaped; the validator must reject it with 400.
    String jsonWithControlChar = "{\"text\":\"hola\\u0007mundo\"}";
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content(jsonWithControlChar))
        .andExpect(status().isBadRequest());
  }

  @Test
  void concurrentCreationsNeverExceedTheFiveOpenCap() throws Exception {
    Order order = anyOrder();
    long alreadyOpen = questionRepository.countByOrderIdAndStatus(order.getId(), QuestionStatus.OPEN);
    int attempts = 10;
    final String ip = testIp;
    AtomicInteger created = new AtomicInteger();
    AtomicInteger rejectedWith429 = new AtomicInteger();
    AtomicInteger rejectedWith409 = new AtomicInteger();

    ExecutorService pool = Executors.newFixedThreadPool(attempts);
    CountDownLatch ready = new CountDownLatch(attempts);
    CountDownLatch start = new CountDownLatch(1);
    for (int i = 0; i < attempts; i++) {
      final int index = i;
      pool.submit(() -> {
        try {
          ready.countDown();
          start.await(5, TimeUnit.SECONDS);
          var result = mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
              .with(remoteAddr(ip))
              .contentType(MediaType.APPLICATION_JSON)
              .content(bodyFor("pregunta concurrente " + index)))
              .andReturn();
          int status = result.getResponse().getStatus();
          if (status == 201) {
            created.incrementAndGet();
          } else if (status == 429) {
            rejectedWith429.incrementAndGet();
          } else if (status == 409) {
            rejectedWith409.incrementAndGet();
          }
        } catch (Exception e) {
          throw new RuntimeException(e);
        }
      });
    }
    ready.await(5, TimeUnit.SECONDS);
    start.countDown();
    pool.shutdown();
    pool.awaitTermination(30, TimeUnit.SECONDS);

    long openNow = questionRepository.countByOrderIdAndStatus(order.getId(), QuestionStatus.OPEN);
    assertThat(openNow).isLessThanOrEqualTo(5);
    assertThat(created.get() + rejectedWith429.get() + rejectedWith409.get()).isEqualTo(attempts);
    // The cap leaves room for (5 - alreadyOpen) new questions at most
    assertThat(created.get()).isLessThanOrEqualTo(5 - (int) alreadyOpen);
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void questionWithValidOrderItemIsCreated() throws Exception {
    OrderItem item = orderItemRepository.findAll().stream()
        .filter(i -> questionRepository.countByOrderIdAndStatus(i.getOrderId(), QuestionStatus.OPEN) < 5)
        .findFirst().orElseThrow();
    Order order = orderRepository.findById(item.getOrderId()).orElseThrow();
    mockMvc.perform(post("/api/buyer/orders/" + order.getId() + "/questions")
        .with(remoteAddr(testIp))
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"orderItemId\":\"" + item.getId() + "\",\"text\":\"¿Este ítem tiene garantía extendida?\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("OPEN"));
    Question saved = questionRepository.findByOrderIdAndSellerIdOrderByCreatedAtAsc(
        order.getId(), order.getSellerId()).stream()
        .filter(q -> q.getOrderItemId() != null && q.getOrderItemId().equals(item.getId()))
        .findFirst().orElseThrow();
    assertThat(saved.getOrderItemId()).isEqualTo(item.getId());
  }
}

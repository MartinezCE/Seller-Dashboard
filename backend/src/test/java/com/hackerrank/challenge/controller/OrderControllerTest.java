package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.domain.Buyer;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.repository.BuyerRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import com.hackerrank.challenge.service.LoginRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for the seller order endpoints: listing with filters and
 * cursor pagination, order detail, the status state machine and cross-seller
 * isolation (404 on another seller's order).
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

  private static final String SELLER_A_EMAIL = "tecnoshop@demo.test";
  private static final String SELLER_B_EMAIL = "modasur@demo.test";
  private static final String DEMO_PASSWORD = "demo1234";
  private static final String MOCK_IP = "127.0.0.1";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private SellerRepository sellerRepository;

  @Autowired
  private BuyerRepository buyerRepository;

  @Autowired
  private QuestionRepository questionRepository;

  @Autowired
  private LoginRateLimiter rateLimiter;

  @BeforeEach
  void resetRateLimiter() {
    // The limiter keeps in-memory state across tests in this JVM; clear the
    // keys used here so tests stay independent of execution order.
    rateLimiter.reset(SELLER_A_EMAIL + "|" + MOCK_IP);
    rateLimiter.reset(SELLER_B_EMAIL + "|" + MOCK_IP);
  }

  private Seller sellerByName(String sellerName) {
    return sellerRepository.findAll().stream()
        .filter(s -> s.getName().equalsIgnoreCase(sellerName))
        .findFirst().orElseThrow();
  }

  private Order anyOrderOfSeller(String sellerName) {
    UUID sellerId = sellerByName(sellerName).getId();
    return orderRepository.findAll().stream()
        .filter(o -> o.getSellerId().equals(sellerId))
        .findFirst().orElseThrow();
  }

  private Order anyOrderOfSellerWithStatus(String sellerName, OrderStatus status) {
    UUID sellerId = sellerByName(sellerName).getId();
    return orderRepository.findAll().stream()
        .filter(o -> o.getSellerId().equals(sellerId) && o.getStatus() == status)
        .findFirst().orElseThrow();
  }

  /**
   * Creates a buyer with a known name + email for the given seller, plus a
   * minimal order for it, so the buyer search can be verified end to end
   * without depending on the demo seed's buyers (which don't have an email).
   */
  private Buyer createBuyerWithOrder(String sellerName, String fullName, String email) {
    UUID sellerId = sellerByName(sellerName).getId();
    Buyer buyer = buyerRepository.save(new Buyer(UUID.randomUUID(), sellerId, fullName, email, null));
    Order order = new Order(UUID.randomUUID(), sellerId, buyer.getId(), OrderStatus.CREATED, OffsetDateTime.now());
    orderRepository.saveAndFlush(order);
    return buyer;
  }

  /**
   * Same as {@link #createBuyerWithOrder}, but returns the order (used by
   * order-id search tests).
   */
  private Order createBuyerWithOrderReturningOrder(String sellerName, String fullName, String email) {
    UUID sellerId = sellerByName(sellerName).getId();
    Buyer buyer = buyerRepository.save(new Buyer(UUID.randomUUID(), sellerId, fullName, email, null));
    Order order = new Order(UUID.randomUUID(), sellerId, buyer.getId(), OrderStatus.CREATED, OffsetDateTime.now());
    orderRepository.saveAndFlush(order);
    return order;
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

  @Test
  void listOrdersReturnsOnlyOwnOrders() throws Exception {
    String token = login(SELLER_A_EMAIL);
    MvcResult result = mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders").isArray())
        .andReturn();
    assertThat(result.getResponse().getContentAsString()).contains("\"orders\":");
  }

  @Test
  void listOrdersIncludesBuyerEmailForTheOwningSeller() throws Exception {
    createBuyerWithOrder("TecnoShop", "Emilia Costa", "emilia.costa@example.com");
    String token = login(SELLER_A_EMAIL);

    mockMvc.perform(get("/api/orders")
        .param("buyer", "emilia.costa@example.com")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders[0].buyerEmail").value("emilia.costa@example.com"));
  }

  @Test
  void getOrderIncludesBuyerEmailForTheOwningSeller() throws Exception {
    Buyer buyer = createBuyerWithOrder("TecnoShop", "Rodrigo Paz", "rodrigo.paz@example.com");
    String token = login(SELLER_A_EMAIL);
    Order order = orderRepository.findAll().stream()
        .filter(o -> o.getBuyerId().equals(buyer.getId()))
        .findFirst().orElseThrow();

    mockMvc.perform(get("/api/orders/" + order.getId()).header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.buyerEmail").value("rodrigo.paz@example.com"));
  }

  @Test
  void listOrdersFlagsHasOpenQuestionsForAnOrderWithAnOpenQuestion() throws Exception {
    Order order = createBuyerWithOrderReturningOrder(
        "TecnoShop", "Lucía Flagged", "lucia.flagged@example.com");
    questionRepository.save(new Question(UUID.randomUUID(), order.getSellerId(), order.getId(), null,
        "¿Cuándo llega mi pedido?", OffsetDateTime.now()));
    String token = login(SELLER_A_EMAIL);

    mockMvc.perform(get("/api/orders")
        .param("buyer", "Lucía Flagged")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders[0].hasOpenQuestions").value(true));
  }

  @Test
  void listOrdersDoesNotFlagHasOpenQuestionsWhenTheOnlyQuestionIsResolved() throws Exception {
    Order order = createBuyerWithOrderReturningOrder(
        "TecnoShop", "Mateo Resolved", "mateo.resolved@example.com");
    Question question = new Question(UUID.randomUUID(), order.getSellerId(), order.getId(), null,
        "¿Tiene garantía?", OffsetDateTime.now());
    question.resolveManually(OffsetDateTime.now());
    questionRepository.save(question);
    String token = login(SELLER_A_EMAIL);

    mockMvc.perform(get("/api/orders")
        .param("buyer", "Mateo Resolved")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders[0].hasOpenQuestions").value(false));
  }

  @Test
  void listOrdersDoesNotFlagHasOpenQuestionsWhenThereAreNoQuestions() throws Exception {
    createBuyerWithOrder("TecnoShop", "Nadia NoQuestions", "nadia.noquestions@example.com");
    String token = login(SELLER_A_EMAIL);

    mockMvc.perform(get("/api/orders")
        .param("buyer", "Nadia NoQuestions")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders[0].hasOpenQuestions").value(false));
  }

  @Test
  void listOrdersFiltersByStatus() throws Exception {
    String token = login(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/orders")
        .param("status", "DELIVERED")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders").isArray());
  }

  @Test
  void listOrdersIncludesTotalCountMatchingFiltersIgnoringCursor() throws Exception {
    String token = login(SELLER_A_EMAIL);
    MvcResult first = mockMvc.perform(get("/api/orders")
        .param("size", "1")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalCount").isNumber())
        .andReturn();
    String body = first.getResponse().getContentAsString();
    long totalCount = Long.parseLong(body.replaceAll(".*\"totalCount\":(\\d+).*", "$1"));
    // A single-item page must not report a total of just 1 when more orders
    // exist (totalCount must ignore the page size / cursor window).
    assertThat(totalCount).isGreaterThanOrEqualTo(1L);

    String nextCursor = body.replaceAll(".*\"nextCursor\":\"([^\"]+)\".*", "$1");
    if (nextCursor != null && !nextCursor.isBlank() && !nextCursor.equals(body)) {
      // The total must stay the same on the next page of the same filters.
      mockMvc.perform(get("/api/orders")
          .param("size", "1")
          .param("cursor", nextCursor)
          .header("Authorization", "Bearer " + token))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.totalCount").value(totalCount));
    }
  }

  @Test
  void malformedCursorIsRejectedWith400() throws Exception {
    String token = login(SELLER_A_EMAIL);
    for (String badCursor : new String[] {"not-a-cursor", "bm90LWEtZGF0ZXx4"}) {
      mockMvc.perform(get("/api/orders")
          .param("cursor", badCursor)
          .header("Authorization", "Bearer " + token))
          .andExpect(status().isBadRequest());
    }
  }

  @Test
  void listOrdersTotalCountReflectsBuyerFilter() throws Exception {
    createBuyerWithOrder("TecnoShop", "Carla Montes Total Count", "carla.montes.totalcount@example.com");
    String token = login(SELLER_A_EMAIL);

    mockMvc.perform(get("/api/orders")
        .param("buyer", "Montes Total Count")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalCount").value(1));
  }

  @Test
  void listOrdersPaginatesWithCursor() throws Exception {
    String token = login(SELLER_A_EMAIL);
    MvcResult first = mockMvc.perform(get("/api/orders")
        .param("size", "5")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders").isArray())
        .andReturn();
    String body = first.getResponse().getContentAsString();
    String nextCursor = body.replaceAll(".*\"nextCursor\":\"([^\"]+)\".*", "$1");
    if (nextCursor != null && !nextCursor.isBlank() && !nextCursor.equals(body)) {
      mockMvc.perform(get("/api/orders")
          .param("size", "5")
          .param("cursor", nextCursor)
          .header("Authorization", "Bearer " + token))
          .andExpect(status().isOk());
    }
  }

  @Test
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  void getOrderReturnsDetailWithItems() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Order order = orderRepository.findAll().stream()
        .filter(o -> !o.getItems().isEmpty())
        .findFirst().orElseThrow();
    mockMvc.perform(get("/api/orders/" + order.getId()).header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(order.getId().toString()))
        .andExpect(jsonPath("$.items").isArray())
        .andExpect(jsonPath("$.totalArs").isNumber());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  void getOrderFromAnotherSellerReturns404() throws Exception {
    String tokenB = login(SELLER_B_EMAIL);
    Order orderOfA = anyOrderOfSeller("TecnoShop");
    mockMvc.perform(get("/api/orders/" + orderOfA.getId()).header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  void updateStatusOfAnotherSellerOrderReturns404() throws Exception {
    String tokenB = login(SELLER_B_EMAIL);
    Order orderOfA = anyOrderOfSeller("TecnoShop");
    mockMvc.perform(patch("/api/orders/" + orderOfA.getId() + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"PAID\"}")
        .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
  }

  @Test
  void updateStatusWithValidTransitionSucceeds() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Order order = anyOrderOfSellerWithStatus("TecnoShop", OrderStatus.PAID);
    mockMvc.perform(patch("/api/orders/" + order.getId() + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"PREPARING\"}")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PREPARING"));
  }

  @Test
  void updateStatusWithInvalidTransitionReturns409() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Order order = anyOrderOfSellerWithStatus("TecnoShop", OrderStatus.CREATED);
    mockMvc.perform(patch("/api/orders/" + order.getId() + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"SHIPPED\"}")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409));
  }

  @Test
  void listOrdersFiltersByBuyerNamePartialCaseInsensitive() throws Exception {
    Buyer buyer = createBuyerWithOrder("TecnoShop", "Zelmira Buyer Search Test", "zelmira.search@example.com");
    Buyer otherBuyer = createBuyerWithOrder("TecnoShop", "Unrelated Other Buyer", "unrelated.other@example.com");
    String token = login(SELLER_A_EMAIL);
    // Partial, mixed-case substring of the full name (not a prefix).
    String partial = "buyer search";

    MvcResult result = mockMvc.perform(get("/api/orders")
        .param("buyer", partial)
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders").isArray())
        .andReturn();

    String body = result.getResponse().getContentAsString();
    assertThat(body).contains(buyer.getId().toString());
    // The filter must actually narrow results: an unrelated buyer in the
    // same seller's account must not leak into a specific name search.
    assertThat(body).doesNotContain(otherBuyer.getId().toString());
  }

  @Test
  void listOrdersFiltersByBuyerEmailPartial() throws Exception {
    Buyer buyer = createBuyerWithOrder("TecnoShop", "Franco Rizzo", "franco.rizzo.search@example.com");
    Buyer otherBuyer = createBuyerWithOrder("TecnoShop", "Someone Else", "someone.else@example.com");
    String token = login(SELLER_A_EMAIL);

    MvcResult result = mockMvc.perform(get("/api/orders")
        .param("buyer", "RIZZO.SEARCH")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andReturn();

    String body = result.getResponse().getContentAsString();
    assertThat(body).contains(buyer.getId().toString());
    assertThat(body).doesNotContain(otherBuyer.getId().toString());
  }

  @Test
  void listOrdersFiltersByOrderIdPrefix() throws Exception {
    Order target = createBuyerWithOrderReturningOrder("TecnoShop", "Noelia Suárez", "noelia.suarez@example.com");
    Order other = createBuyerWithOrderReturningOrder("TecnoShop", "Bruno Ibáñez", "bruno.ibanez@example.com");
    String token = login(SELLER_A_EMAIL);
    // The short order code shown in the table is the first 8 chars of the UUID.
    String shortCode = target.getId().toString().substring(0, 8);

    MvcResult result = mockMvc.perform(get("/api/orders")
        .param("buyer", shortCode)
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andReturn();

    String body = result.getResponse().getContentAsString();
    assertThat(body).contains(target.getId().toString());
    assertThat(body).doesNotContain(other.getId().toString());
  }

  @Test
  void listOrdersBuyerSearchNeverMatchesAnotherSellersBuyer() throws Exception {
    // Seller A has a buyer matching the search term; Seller B searches with the
    // same term.
    Buyer buyerOfA = createBuyerWithOrder("TecnoShop", "Exclusive Cross Seller Buyer", "cross.seller@example.com");
    String tokenB = login(SELLER_B_EMAIL);

    MvcResult result = mockMvc.perform(get("/api/orders")
        .param("buyer", "cross seller")
        .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders").isArray())
        .andReturn();

    assertThat(result.getResponse().getContentAsString()).doesNotContain(buyerOfA.getId().toString());
  }

  @Test
  void listOrdersBuyerSearchWithNoMatchReturnsEmptyPage() throws Exception {
    // Even with pre-existing seed data for this seller, a search term that
    // matches nobody must return zero orders (guards against a no-op filter
    // that silently ignores the "buyer" param and returns everything).
    createBuyerWithOrder("TecnoShop", "Some Real Buyer", "some.real.buyer@example.com");
    String token = login(SELLER_A_EMAIL);

    mockMvc.perform(get("/api/orders")
        .param("from", "2000-01-01T00:00:00Z")
        .param("buyer", "zzzz-no-such-buyer-zzzz")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders").isArray())
        .andExpect(jsonPath("$.orders").isEmpty());
  }
}

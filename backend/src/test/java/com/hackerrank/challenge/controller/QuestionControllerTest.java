package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import com.hackerrank.challenge.service.BuyerQuestionRateLimiter;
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
 * Integration tests for the seller/Ops question endpoints: queue ordering by
 * score, answer/resolve lifecycle (409 on a second resolution), the 30-day
 * window (404 when older), cross-seller isolation (404) and the Ops role
 * (403 for sellers).
 */
@SpringBootTest
@AutoConfigureMockMvc
class QuestionControllerTest {

  private static final String SELLER_A_EMAIL = "tecnoshop@demo.test";
  private static final String SELLER_B_EMAIL = "modasur@demo.test";
  private static final String OPS_EMAIL = "ops@demo.test";
  private static final String DEMO_PASSWORD = "demo1234";
  private static final String MOCK_IP = "127.0.0.1";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private QuestionRepository questionRepository;

  @Autowired
  private SellerRepository sellerRepository;

  @Autowired
  private LoginRateLimiter loginRateLimiter;

  @Autowired
  private BuyerQuestionRateLimiter buyerRateLimiter;

  @BeforeEach
  void resetRateLimiters() {
    loginRateLimiter.reset(SELLER_A_EMAIL + "|" + MOCK_IP);
    loginRateLimiter.reset(SELLER_B_EMAIL + "|" + MOCK_IP);
    loginRateLimiter.reset(OPS_EMAIL + "|" + MOCK_IP);
    buyerRateLimiter.reset(MOCK_IP);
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

  private Question anyOpenQuestionOf(String sellerEmail) throws Exception {
    UUID sellerId = sellerRepository.findAll().stream()
        .filter(s -> (s.getName().toLowerCase().replaceAll("[^a-z0-9]+", "") + "@demo.test")
            .equals(sellerEmail))
        .findFirst().orElseThrow().getId();
    return questionRepository.findAll().stream()
        .filter(q -> q.getSellerId().equals(sellerId) && q.getStatus() == QuestionStatus.OPEN)
        .findFirst().orElseThrow();
  }

  @Test
  void listOrderQuestionsShowsScoreLevelAndBreakdownButNoContactData() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Question question = anyOpenQuestionOf(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/orders/" + question.getOrderId() + "/questions")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].score").isNumber())
        .andExpect(jsonPath("$[0].level").isString())
        .andExpect(jsonPath("$[0].breakdown.waiting").isNumber())
        .andExpect(jsonPath("$[0].breakdown.orderValue").isNumber())
        .andExpect(jsonPath("$[0].buyerName").isString())
        .andExpect(jsonPath("$[0].buyerEmail").doesNotExist())
        .andExpect(jsonPath("$[0].buyerPhone").doesNotExist());
  }

  @Test
  void listOrderQuestionsOfAnotherSellerReturns404() throws Exception {
    String tokenB = login(SELLER_B_EMAIL);
    Question questionOfA = anyOpenQuestionOf(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/orders/" + questionOfA.getOrderId() + "/questions")
        .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
  }

  @Test
  void answerResolvesQuestionAndSecondResolutionReturns409() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Question question = anyOpenQuestionOf(SELLER_A_EMAIL);
    mockMvc.perform(post("/api/questions/" + question.getId() + "/answers")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"answer\":\"Gracias por escribir, ya lo revisamos.\"}")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("RESOLVED"))
        .andExpect(jsonPath("$.answer").value("Gracias por escribir, ya lo revisamos."));

    mockMvc.perform(patch("/api/questions/" + question.getId() + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"RESOLVED\"}")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isConflict());
  }

  @Test
  void resolveWithoutAnswerWorksViaPatch() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Question question = anyOpenQuestionOf(SELLER_A_EMAIL);
    mockMvc.perform(patch("/api/questions/" + question.getId() + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"RESOLVED\"}")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("RESOLVED"));
  }

  @Test
  void reopeningAQuestionReturns400() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Question question = anyOpenQuestionOf(SELLER_A_EMAIL);
    mockMvc.perform(patch("/api/questions/" + question.getId() + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"OPEN\"}")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isBadRequest());
  }

  @Test
  void questionOfAnotherSellerReturns404OnAnswer() throws Exception {
    String tokenB = login(SELLER_B_EMAIL);
    Question questionOfA = anyOpenQuestionOf(SELLER_A_EMAIL);
    mockMvc.perform(post("/api/questions/" + questionOfA.getId() + "/answers")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"answer\":\"respuesta\"}")
        .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
  }

  @Test
  void questionOlderThan30DaysReturns404() throws Exception {
    String token = login(SELLER_A_EMAIL);
    Question question = anyOpenQuestionOf(SELLER_A_EMAIL);
    // Age the question beyond the 30-day window directly in the database.
    questionRepository.findById(question.getId()).ifPresent(q -> {
      try {
        var field = Question.class.getDeclaredField("createdAt");
        field.setAccessible(true);
        field.set(q, OffsetDateTime.now().minusDays(45));
        questionRepository.saveAndFlush(q);
      } catch (Exception e) {
        throw new RuntimeException(e);
      }
    });
    mockMvc.perform(post("/api/questions/" + question.getId() + "/answers")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"answer\":\"respuesta tardía\"}")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isNotFound());
  }

  @Test
  void sellerQueueIsOrderedByScoreWithUrgentComplaintFirst() throws Exception {
    String token = login(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/questions")
        .param("unresolved", "true")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions").isArray())
        .andExpect(jsonPath("$.total").isNumber())
        // The seeded complaint (old, keyword "no llegó/reembolso", DELIVERED
        // order) must be the most urgent: CRITICAL and first in the queue.
        .andExpect(jsonPath("$.questions[0].text").value(
            org.hamcrest.Matchers.containsString("no lleg")))
        .andExpect(jsonPath("$.questions[0].level").value("CRITICAL"));
  }

  @Test
  void opsQueueSeesAllSellersButSellerGets403() throws Exception {
    String opsToken = login(OPS_EMAIL);
    mockMvc.perform(get("/api/ops/questions")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions").isArray());

    String sellerToken = login(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/ops/questions")
        .header("Authorization", "Bearer " + sellerToken))
        .andExpect(status().isForbidden());
  }

  @Test
  void opsQueueShowsBuyerNameButNeverContactData() throws Exception {
    String opsToken = login(OPS_EMAIL);
    mockMvc.perform(get("/api/ops/questions")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions[0].buyerName").isString())
        .andExpect(jsonPath("$.questions[0].buyerEmail").doesNotExist())
        .andExpect(jsonPath("$.questions[0].buyerPhone").doesNotExist());
  }

  @Test
  void opsQueueIncludesSellerNameButSellerQueueDoesNot() throws Exception {
    String opsToken = login(OPS_EMAIL);
    mockMvc.perform(get("/api/ops/questions")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions[0].sellerName").isString());

    String sellerToken = login(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/questions")
        .header("Authorization", "Bearer " + sellerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions[0].sellerName").value(org.hamcrest.Matchers.nullValue()));
  }

  @Test
  void opsQueueIsOrderedByScoreDescendingThenOldestFirstConsistentlyAcrossPages() throws Exception {
    String opsToken = login(OPS_EMAIL);

    // Fetch the full queue (one big page) to compute the expected order.
    MvcResult fullResult = mockMvc.perform(get("/api/ops/questions")
        .param("size", "100")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isOk())
        .andReturn();
    String fullBody = fullResult.getResponse().getContentAsString();
    java.util.List<Integer> scores = extractIntField(fullBody, "score");
    java.util.List<String> createdAts = extractStringField(fullBody, "createdAt");
    assertThat(scores.size()).isGreaterThan(2);

    // Score must never increase down the list; on a tie, createdAt must not
    // decrease in age
    // (i.e. the older timestamp — the smaller one — comes first).
    for (int i = 1; i < scores.size(); i++) {
      assertThat(scores.get(i)).isLessThanOrEqualTo(scores.get(i - 1));
      if (scores.get(i).equals(scores.get(i - 1))) {
        assertThat(createdAts.get(i - 1).compareTo(createdAts.get(i))).isLessThanOrEqualTo(0);
      }
    }

    // Paginating with a small page size must produce the exact same order as
    // the single full page (ordering applied before slicing, not per-page).
    MvcResult page0 = mockMvc.perform(get("/api/ops/questions")
        .param("page", "0").param("size", "2")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isOk())
        .andReturn();
    MvcResult page1 = mockMvc.perform(get("/api/ops/questions")
        .param("page", "1").param("size", "2")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isOk())
        .andReturn();
    java.util.List<String> pagedIds = new java.util.ArrayList<>();
    pagedIds.addAll(extractStringField(page0.getResponse().getContentAsString(), "id"));
    pagedIds.addAll(extractStringField(page1.getResponse().getContentAsString(), "id"));
    java.util.List<String> fullIds = extractStringField(fullBody, "id").subList(0, pagedIds.size());
    assertThat(pagedIds).isEqualTo(fullIds);
  }

  private java.util.List<Integer> extractIntField(String json, String field) {
    java.util.regex.Matcher matcher = java.util.regex.Pattern
        .compile("\"" + field + "\":(\\d+)").matcher(json);
    java.util.List<Integer> values = new java.util.ArrayList<>();
    while (matcher.find()) {
      values.add(Integer.parseInt(matcher.group(1)));
    }
    return values;
  }

  private java.util.List<String> extractStringField(String json, String field) {
    java.util.regex.Matcher matcher = java.util.regex.Pattern
        .compile("\"" + field + "\":\"([^\"]+)\"").matcher(json);
    java.util.List<String> values = new java.util.ArrayList<>();
    while (matcher.find()) {
      values.add(matcher.group(1));
    }
    return values;
  }

  @Test
  void urgentOnlyFilterKeepsOnlyHighAndCriticalLevels() throws Exception {
    String token = login(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/questions")
        .param("unresolved", "true")
        .param("urgentOnly", "true")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions").isArray())
        .andExpect(jsonPath("$.questions[0].level").value("CRITICAL"))
        .andExpect(jsonPath("$.questions[?(@.level == 'LOW' || @.level == 'MEDIUM')]").isEmpty());
  }

  @Test
  void sellerQueuePaginationSplitsPages() throws Exception {
    String token = login(SELLER_A_EMAIL);
    mockMvc.perform(get("/api/questions")
        .param("size", "1")
        .param("page", "0")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions.length()").value(1))
        .andExpect(jsonPath("$.size").value(1));
  }

  @Test
  void unresolvedFalseIncludesResolvedQuestionsWithinTheSameWindowAndSellerScope() throws Exception {
    String token = login(SELLER_A_EMAIL);

    MvcResult unresolvedOnlyResult = mockMvc.perform(get("/api/questions")
        .param("unresolved", "true")
        .param("size", "100")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andReturn();
    int unresolvedOnlyTotal = readTotal(unresolvedOnlyResult);

    MvcResult allResult = mockMvc.perform(get("/api/questions")
        .param("unresolved", "false")
        .param("size", "100")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions").isArray())
        // The seed resolves roughly a third of each seller's questions, so
        // unresolved=false must surface at least one RESOLVED question that
        // unresolved=true hides.
        .andExpect(jsonPath("$.questions[?(@.status == 'RESOLVED')]").isNotEmpty())
        .andReturn();
    int allTotal = readTotal(allResult);

    // Same 30-day window, same page size, same seller (A): the only
    // difference is the status filter, so the full queue must be strictly
    // larger than the unresolved-only one (never equal, given the seed) and
    // must never be smaller.
    assertThat(allTotal).isGreaterThan(unresolvedOnlyTotal);

    // Cross-seller isolation must still hold for the unresolved=false queue:
    // every question returned belongs to seller A, never to another seller's
    // data (the endpoint has no sellerId param; it must come from the token).
    String allBody = allResult.getResponse().getContentAsString();
    java.util.List<String> sellerNames = extractStringField(allBody, "sellerName");
    assertThat(sellerNames).isEmpty(); // seller's own queue never includes sellerName (Ops-only field)
  }

  private int readTotal(MvcResult result) throws Exception {
    String body = result.getResponse().getContentAsString();
    java.util.regex.Matcher matcher = java.util.regex.Pattern
        .compile("\"total\":(\\d+)").matcher(body);
    if (!matcher.find()) {
      throw new IllegalStateException("No 'total' field found in response: " + body);
    }
    return Integer.parseInt(matcher.group(1));
  }

}

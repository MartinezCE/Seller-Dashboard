package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.service.LoginRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for login, rate limiting and token-based access.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

  private static final String FRONTEND_ORIGIN = "http://localhost:3000";
  private static final String SELLER_EMAIL = "tecnoshop@demo.test";
  private static final String SELLER_B_EMAIL = "modasur@demo.test";
  private static final String OPS_EMAIL = "ops@demo.test";
  private static final String SELLER_C_EMAIL = "hogarfeliz@demo.test";
  private static final String DEMO_PASSWORD = "demo1234";
  private static final String MOCK_IP = "127.0.0.1";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private LoginRateLimiter rateLimiter;

  @BeforeEach
  void resetRateLimiter() {
    // The limiter keeps in-memory state across tests in this JVM; clear the
    // keys used here so tests stay independent of execution order.
    rateLimiter.reset(SELLER_EMAIL + "|" + MOCK_IP);
    rateLimiter.reset(SELLER_B_EMAIL + "|" + MOCK_IP);
    rateLimiter.reset(OPS_EMAIL + "|" + MOCK_IP);
    rateLimiter.reset(SELLER_C_EMAIL + "|" + MOCK_IP);
  }

  @Test
  void loginWithValidCredentialsReturnsTokenWithSellerClaims() throws Exception {
    mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + SELLER_EMAIL + "\",\"password\":\"" + DEMO_PASSWORD + "\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.accessToken").isString())
        .andExpect(jsonPath("$.tokenType").value("Bearer"))
        .andExpect(jsonPath("$.expiresIn").value(3600));
  }

  @Test
  void loginWithWrongPasswordReturns401ProblemDetail() throws Exception {
    mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + SELLER_EMAIL + "\",\"password\":\"wrong-pass\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.status").value(401));
  }

  @Test
  void loginWithMalformedBodyReturns400() throws Exception {
    mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"not-an-email\",\"password\":\"x\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400));
  }

  @Test
  void loginIsBlockedAfterFiveFailedAttempts() throws Exception {
    String email = SELLER_B_EMAIL;
    String body = "{\"email\":\"" + email + "\",\"password\":\"wrong-pass\"}";
    for (int i = 0; i < 5; i++) {
      mockMvc.perform(post("/api/auth/tokens").contentType(MediaType.APPLICATION_JSON).content(body))
          .andExpect(status().isUnauthorized());
    }
    mockMvc.perform(post("/api/auth/tokens").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.status").value(429));
    // Even valid credentials are rejected while blocked.
    mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + email + "\",\"password\":\"" + DEMO_PASSWORD + "\"}"))
        .andExpect(status().isTooManyRequests());
  }

  @Test
  void successfulLoginResetsFailedAttemptCounter() throws Exception {
    String wrongBody = "{\"email\":\"" + SELLER_EMAIL + "\",\"password\":\"wrong-pass\"}";
    // 4 failures: under the limit of 5, so still not blocked.
    for (int i = 0; i < 4; i++) {
      mockMvc.perform(post("/api/auth/tokens").contentType(MediaType.APPLICATION_JSON).content(wrongBody))
          .andExpect(status().isUnauthorized());
    }
    // A successful login must reset the failed-attempt counter (no 429).
    mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + SELLER_EMAIL + "\",\"password\":\"" + DEMO_PASSWORD + "\"}"))
        .andExpect(status().isCreated());
    // 4 more failures must still be under the limit: the success reset the count.
    for (int i = 0; i < 4; i++) {
      mockMvc.perform(post("/api/auth/tokens").contentType(MediaType.APPLICATION_JSON).content(wrongBody))
          .andExpect(status().isUnauthorized());
    }
  }

  @Test
  void validTokenGrantsAccessToMeWithSellerIdFromToken() throws Exception {
    String token = loginAndGetToken(SELLER_EMAIL);
    mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(SELLER_EMAIL))
        .andExpect(jsonPath("$.role").value("SELLER"))
        .andExpect(jsonPath("$.sellerId").isString());
  }

  @Test
  void opsTokenHasNoSellerId() throws Exception {
    String token = loginAndGetToken(OPS_EMAIL);
    mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value("OPS"))
        .andExpect(jsonPath("$.sellerId").doesNotExist());
  }

  @Test
  void meWithoutTokenReturns401WithCorsHeaders() throws Exception {
    mockMvc.perform(get("/api/me").header("Origin", FRONTEND_ORIGIN))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("Access-Control-Allow-Origin", FRONTEND_ORIGIN))
        .andExpect(jsonPath("$.status").value(401));
  }

  @Test
  void tokenTamperingIsRejected() throws Exception {
    String token = loginAndGetToken(SELLER_EMAIL);
    String tampered = token.substring(0, token.length() - 2) + "xx";
    mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + tampered))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void expiredTokenIsRejected() throws Exception {
    String expired = issueExpiredToken();
    mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + expired))
        .andExpect(status().isUnauthorized());
  }

  private String loginAndGetToken(String email) throws Exception {
    MvcResult result = mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + email + "\",\"password\":\"" + DEMO_PASSWORD + "\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    String body = result.getResponse().getContentAsString();
    return body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
  }

  private String issueExpiredToken() throws Exception {
    // Login to get the user's id, then sign an already-expired token with the
    // same encoder configured in the app.
    String token = loginAndGetToken("hogarfeliz@demo.test");
    String[] parts = token.split("\\.");
    String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]));
    String subject = payload.replaceAll(".*\"sub\":\"([^\"]+)\".*", "$1");
    String role = payload.replaceAll(".*\"role\":\"([^\"]+)\".*", "$1");
    String sellerId = payload.replaceAll(".*\"sellerId\":\"([^\"]+)\".*", "$1");

    java.time.Instant now = java.time.Instant.now();
    org.springframework.security.oauth2.jwt.JwtClaimsSet claims = org.springframework.security.oauth2.jwt.JwtClaimsSet
        .builder()
        .subject(subject)
        .issuedAt(now.minusSeconds(7200))
        .expiresAt(now.minusSeconds(3600))
        .claim("role", role)
        .claim("sellerId", sellerId)
        .build();
    org.springframework.security.oauth2.jwt.JwsHeader header = org.springframework.security.oauth2.jwt.JwsHeader
        .with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
    assertThat(jwtEncoder).isNotNull();
    return jwtEncoder
        .encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(header, claims))
        .getTokenValue();
  }

  @Autowired
  private org.springframework.security.oauth2.jwt.JwtEncoder jwtEncoder;
}

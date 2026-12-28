package com.hackerrank.challenge.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Dedicated tests for {@link MeController}: GET /api/me must return the
 * authenticated user's data for a valid token, and reject requests without
 * one with 401.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MeControllerTest {

  private static final String SELLER_EMAIL = "tecnoshop@demo.test";
  private static final String DEMO_PASSWORD = "demo1234";

  @Autowired
  private MockMvc mockMvc;

  @Test
  void meWithValidTokenReturnsAuthenticatedUserData() throws Exception {
    String token = loginAndGetToken(SELLER_EMAIL);

    mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").isString())
        .andExpect(jsonPath("$.email").value(SELLER_EMAIL))
        .andExpect(jsonPath("$.role").value("SELLER"))
        .andExpect(jsonPath("$.sellerId").isString());
  }

  @Test
  void meWithoutTokenReturns401() throws Exception {
    mockMvc.perform(get("/api/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.status").value(401));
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
}

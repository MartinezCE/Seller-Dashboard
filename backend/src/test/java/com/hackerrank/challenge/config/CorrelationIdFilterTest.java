package com.hackerrank.challenge.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every response carries an X-Correlation-Id: the client-supplied value when
 * it is safe, a generated UUID otherwise — including 401s produced by Spring
 * Security, which run before MVC.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CorrelationIdFilterTest {

  private static final String UUID_PATTERN = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

  @Autowired
  private MockMvc mockMvc;

  @Test
  void echoesBackAValidClientCorrelationId() throws Exception {
    mockMvc.perform(get("/actuator/health").header(CorrelationIdFilter.HEADER, "req-abc-123"))
        .andExpect(status().isOk())
        .andExpect(header().string(CorrelationIdFilter.HEADER, "req-abc-123"));
  }

  @Test
  void generatesACorrelationIdWhenMissing() throws Exception {
    String correlationId = mockMvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getHeader(CorrelationIdFilter.HEADER);
    assertThat(correlationId).matches(UUID_PATTERN);
  }

  @Test
  void replacesAnUnsafeClientCorrelationId() throws Exception {
    // Too short and with whitespace: rejected, a fresh UUID is issued instead.
    String correlationId = mockMvc.perform(get("/actuator/health").header(CorrelationIdFilter.HEADER, "a b"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getHeader(CorrelationIdFilter.HEADER);
    assertThat(correlationId).matches(UUID_PATTERN);
  }

  @Test
  void unauthorizedResponsesAlsoCarryTheCorrelationId() throws Exception {
    mockMvc.perform(get("/api/me").header(CorrelationIdFilter.HEADER, "req-unauth-42"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(CorrelationIdFilter.HEADER, "req-unauth-42"));
  }
}

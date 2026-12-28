package com.hackerrank.challenge.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the 4 Ops "Vendedores" revenue variation cases against the
 * actual demo seed data (not a synthetic fixture), via the real
 * {@code GET /api/ops/sellers/health} endpoint:
 * <ul>
 * <li>"Librería Norte": current 1500 vs previous 1000 -> +50.0%</li>
 * <li>"Deportes Sur": current 800 vs previous 1000 -> -20.0%</li>
 * <li>"Casa Verde": current 1000 vs previous 1000 -> 0.0%</li>
 * <li>"Tienda Nueva": current 1000 vs previous 0 -> null (no previous
 * data)</li>
 * </ul>
 * No {@code @Transactional} / {@code deleteAll()} here on purpose: this class
 * reads the seed exactly as {@link DevDataSeeder} leaves it (that seeder is a
 * plain {@code CommandLineRunner} with no test-specific profile, so it has
 * already run once — and only once, since it is idempotent — by the time any
 * {@code @SpringBootTest} context is up).
 */
@SpringBootTest
@AutoConfigureMockMvc
class DevDataSeederRevenueVariationTest {

  private static final String OPS_EMAIL = "ops@demo.test";
  private static final String DEMO_PASSWORD = "demo1234";

  @Autowired
  private MockMvc mockMvc;

  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

  private String loginAsOps() throws Exception {
    MvcResult result = mockMvc.perform(post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + OPS_EMAIL + "\",\"password\":\"" + DEMO_PASSWORD + "\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    return result.getResponse().getContentAsString()
        .replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
  }

  /**
   * Fetches {@code GET /api/ops/sellers/health} and returns the seller rows
   * keyed by {@code sellerName}. Parsed via Jackson instead of JsonPath
   * filter expressions, since Jayway's filter parser mishandles accented
   * literals (e.g. "Librería Norte").
   */
  private Map<String, JsonNode> fetchSellersHealthByName() throws Exception {
    String opsToken = loginAsOps();
    MvcResult result = mockMvc.perform(get("/api/ops/sellers/health")
        .header("Authorization", "Bearer " + opsToken))
        .andExpect(status().isOk())
        .andReturn();
    // getContentAsString() without an explicit charset falls back to the
    // response's declared encoding (ISO-8859-1 by default for MockMvc),
    // which mangles accented seller names like "Librería Norte".
    JsonNode root = OBJECT_MAPPER.readTree(
        result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    return StreamSupport.stream(root.spliterator(), false)
        .collect(java.util.stream.Collectors.toMap(node -> node.get("sellerName").asText(), node -> node));
  }

  @Test
  void sellersHealthShowsTheFourRevenueVariationCasesFromTheSeed() throws Exception {
    Map<String, JsonNode> sellersByName = fetchSellersHealthByName();

    // "Sube": 1500 vs 1000 -> +50.0%.
    assertThat(sellersByName.get("Librería Norte").get("revenueVariationPercentage").decimalValue())
        .isCloseTo(new BigDecimal("50.0"), within(new BigDecimal("0.01")));
    // "Baja": 800 vs 1000 -> -20.0%.
    assertThat(sellersByName.get("Deportes Sur").get("revenueVariationPercentage").decimalValue())
        .isCloseTo(new BigDecimal("-20.0"), within(new BigDecimal("0.01")));
    // "Cero": 1000 vs 1000 -> 0.0%.
    assertThat(sellersByName.get("Casa Verde").get("revenueVariationPercentage").decimalValue())
        .isCloseTo(new BigDecimal("0.0"), within(new BigDecimal("0.01")));
    // "Sin comparación": 1000 vs 0 (no previous orders at all) -> null.
    assertThat(sellersByName.get("Tienda Nueva").get("revenueVariationPercentage").isNull()).isTrue();
  }

  @Test
  void sellersHealthBilledRevenueMatchesTheSeededCurrentBlockForEachCase() throws Exception {
    Map<String, JsonNode> sellersByName = fetchSellersHealthByName();

    // billedRevenueLast30DaysArs sums the last 30 days, not just the current
    // 7-day block, but every showcase seller's only orders within 30 days are
    // exactly its current + previous block orders (the "up" seller's extra
    // CANCELLED order must not add to this either).
    // "Sube": current 1500 + previous 1000 = 2500 (the CANCELLED 5000 excluded).
    assertThat(sellersByName.get("Librería Norte").get("billedRevenueLast30DaysArs").decimalValue())
        .isCloseTo(new BigDecimal("2500.0"), within(new BigDecimal("0.01")));
    // "Baja": current 800 + previous 1000 = 1800.
    assertThat(sellersByName.get("Deportes Sur").get("billedRevenueLast30DaysArs").decimalValue())
        .isCloseTo(new BigDecimal("1800.0"), within(new BigDecimal("0.01")));
    // "Cero": current 1000 + previous 1000 = 2000.
    assertThat(sellersByName.get("Casa Verde").get("billedRevenueLast30DaysArs").decimalValue())
        .isCloseTo(new BigDecimal("2000.0"), within(new BigDecimal("0.01")));
    // "Sin comparación": only the current block, 1000.
    assertThat(sellersByName.get("Tienda Nueva").get("billedRevenueLast30DaysArs").decimalValue())
        .isCloseTo(new BigDecimal("1000.0"), within(new BigDecimal("0.01")));
  }
}

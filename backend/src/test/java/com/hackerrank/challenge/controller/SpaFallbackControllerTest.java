package com.hackerrank.challenge.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers the SPA fallback (Hito 0.1): an internal frontend route reloaded
 * directly in the browser (e.g. /orders/123) must be forwarded to
 * index.html, while /api/** and /actuator/** keep their own normal status
 * codes (401 without a token, 404 for an unknown resource) unchanged.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SpaFallbackControllerTest {

  @Autowired
  private MockMvc mockMvc;

  // Note: the test classpath has no compiled frontend under
  // resources/static (that only exists after the Dockerfile's npm build
  // copies dist/ there), so forward:/index.html resolves to a 200 with an
  // empty body/no content-type here instead of real HTML. What matters for
  // this controller is that the request reaches the forward (200), as
  // opposed to falling through to Spring's "no mapping found" 404.

  @Test
  void internalFrontendRouteReloadedDirectlyIsForwardedToIndexHtml() throws Exception {
    mockMvc.perform(get("/orders/123"))
        .andExpect(status().isOk());
  }

  @Test
  void nestedInternalFrontendRouteIsAlsoForwardedToIndexHtml() throws Exception {
    mockMvc.perform(get("/questions/pending"))
        .andExpect(status().isOk());
  }

  @Test
  void unauthenticatedApiRouteStillReturns401NotIndexHtml() throws Exception {
    // /api/** requires a valid JWT: Spring Security rejects it before the
    // request ever reaches a controller/dispatcher "no mapping" 404.
    mockMvc.perform(get("/api/orders"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void unknownApiResourceUnderAuthenticatedRouteStillReturns401NotIndexHtml() throws Exception {
    // Same reasoning: Security's 401 takes precedence over the dispatcher's
    // 404 for any unauthenticated /api/** request, known or not. The SPA
    // fallback must never intercept this path either way.
    mockMvc.perform(get("/api/does-not-exist"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void publicBuyerEndpointIsNotCapturedByTheFallback() throws Exception {
    // POST on a non-API-prefixed-looking but still reserved area is out of
    // scope here; this asserts the fallback only reacts to GET and leaves
    // the real /api/buyer/** POST handling untouched.
    mockMvc.perform(post("/api/buyer/orders/00000000-0000-0000-0000-000000000000/questions")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"text\":\"hola\"}"))
        .andExpect(status().is4xxClientError());
  }

  @Test
  void postToAnInternalFrontendPathIsRejectedNotForwarded() throws Exception {
    // Only GET is public on non-API paths; POST must fall through to
    // anyRequest().authenticated() and return 401, never index.html.
    mockMvc.perform(post("/orders/123"))
        .andExpect(status().isUnauthorized());
  }
}

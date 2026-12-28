package com.hackerrank.challenge.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies which routes are public and which require authentication, and that
 * CORS headers are also present on security-generated 401 responses.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

  private static final String FRONTEND_ORIGIN = "http://localhost:3000";

  @Autowired
  private MockMvc mockMvc;

  @Test
  void actuatorHealthIsPublic() throws Exception {
    mockMvc.perform(get("/actuator/health"))
        .andExpect(status().isOk());
  }

  @Test
  void staticAssetsServedByDockerArePublic() throws Exception {
    // Not present in dev, but must not be blocked by security (404, not 401).
    mockMvc.perform(get("/index.html"))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/assets/app.js"))
        .andExpect(status().isNotFound());
  }

  @Test
  void rootIsPublic() throws Exception {
    mockMvc.perform(get("/"))
        .andExpect(status().isNotFound());
  }

  @Test
  void swaggerIsPublic() throws Exception {
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk());
    mockMvc.perform(get("/swagger-ui/index.html"))
        .andExpect(status().isOk());
  }

  @Test
  void apiEndpointsRequireAuthentication() throws Exception {
    mockMvc.perform(get("/api/me"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void unauthorizedResponseCarriesCorsHeaders() throws Exception {
    mockMvc.perform(get("/api/me").header("Origin", FRONTEND_ORIGIN))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("Access-Control-Allow-Origin", FRONTEND_ORIGIN));
  }

  @Test
  void preflightAllowsAuthorizationHeaderAndPatchMethod() throws Exception {
    mockMvc.perform(options("/api/me")
        .header("Origin", FRONTEND_ORIGIN)
        .header("Access-Control-Request-Method", "PATCH")
        .header("Access-Control-Request-Headers", "Authorization"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", FRONTEND_ORIGIN));
  }

  @Test
  void preflightAllowsMultiLevelHrcdnSubdomainOnPort3000() throws Exception {
    // Real-world VM origin: a single "*" per pattern can't cover both the
    // variable prefix (vm-<uuid>) and extra subdomains between "-3000" and
    // example.test (e.g. .us-vmprovider.projects.example.test), hence the second
    // "*-3000.*.example.test" pattern in application.properties.
    String vmOrigin = "https://vm-00000000-0000-0000-0000-000000000000-3000.us-vmprovider.projects.example.test";
    mockMvc.perform(options("/api/auth/tokens")
        .header("Origin", vmOrigin)
        .header("Access-Control-Request-Method", "POST")
        .header("Access-Control-Request-Headers", "content-type"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", vmOrigin));
  }

  @Test
  void preflightAllowsMultiLevelHrcdnSubdomainOnPort8080() throws Exception {
    // Swagger UI is served by this same backend on port 8080, but the VM proxy
    // exposes each port under its own subdomain, so the browser still sends a
    // real Origin for it (vm-<uuid>-8080.*.example.test) that differs from the
    // 3000 one. Without a dedicated 8080 pattern, "Try it out" in Swagger gets
    // a 403 "Invalid CORS request" on every POST/PATCH.
    String vmOrigin = "https://vm-00000000-0000-0000-0000-000000000000-8080.us-vmprovider.projects.example.test";
    mockMvc.perform(options("/api/questions/6fdb5e7c-f9cb-4f12-9220-6fc51a532156/answers")
        .header("Origin", vmOrigin)
        .header("Access-Control-Request-Method", "POST")
        .header("Access-Control-Request-Headers", "content-type,authorization"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", vmOrigin));
  }

  @Test
  void preflightRejectsOriginOutsideAllowedPatterns() throws Exception {
    mockMvc.perform(options("/api/auth/tokens")
        .header("Origin", "https://evil.example.com")
        .header("Access-Control-Request-Method", "POST")
        .header("Access-Control-Request-Headers", "content-type"))
        .andExpect(status().isForbidden())
        .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
  }

  @Test
  void loginEndpointIsPublic() throws Exception {
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .post("/api/auth/tokens")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"ops@demo.test\",\"password\":\"demo1234\"}"))
        .andExpect(status().isCreated());
  }
}

package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.dto.QuestionMetricsResponse;
import com.hackerrank.challenge.dto.RevenueMetricsResponse;
import com.hackerrank.challenge.service.MetricsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Seller metrics endpoints. Revenue is cached per seller for 5 minutes (the
 * response exposes its calculation timestamp); question metrics are always
 * live. Both are read-only GETs scoped to the sellerId from the JWT.
 */
@RestController
@RequestMapping("/api/metrics")
@Tag(name = "Metrics", description = "Seller dashboard metrics")
@SecurityRequirement(name = "bearerAuth")
public class MetricsController {

  private final MetricsService metricsService;

  public MetricsController(MetricsService metricsService) {
    this.metricsService = metricsService;
  }

  @GetMapping("/revenue")
  @Operation(summary = "Revenue: current vs previous 7-day block, % variation and 6-week series (cached 5 min)", responses = {
      @ApiResponse(responseCode = "200", description = "Revenue metrics with calculation timestamp"),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "403", description = "Authenticated but not a seller account", content = @Content)
  })
  public RevenueMetricsResponse revenueMetrics(@AuthenticationPrincipal Jwt jwt) {
    return metricsService.revenueMetrics(sellerId(jwt));
  }

  @GetMapping("/questions")
  @Operation(summary = "Question metrics (last 30 days, always live): unresolved, urgent, oldest age, avg response time", responses = {
      @ApiResponse(responseCode = "200", description = "Question metrics"),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "403", description = "Authenticated but not a seller account", content = @Content)
  })
  public QuestionMetricsResponse questionMetrics(@AuthenticationPrincipal Jwt jwt) {
    return metricsService.questionMetrics(sellerId(jwt));
  }

  private UUID sellerId(Jwt jwt) {
    String claim = jwt.getClaimAsString("sellerId");
    if (claim == null) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN,
          "This endpoint requires a seller account");
    }
    return UUID.fromString(claim);
  }
}

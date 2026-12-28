package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.dto.QuestionPageResponse;
import com.hackerrank.challenge.dto.SellerHealthResponse;
import com.hackerrank.challenge.service.OpsHealthService;
import com.hackerrank.challenge.service.QuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Ops read-only views: the global unresolved-questions queue (last 30 days,
 * all sellers, ordered by importance score) and the per-seller health view.
 * Buyer contact data is never exposed — only the buyer's name in the queue.
 */
@RestController
@RequestMapping("/api/ops")
@Validated
@Tag(name = "Ops", description = "Operations read-only views")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('OPS')")
public class OpsQuestionController {

  private final QuestionService questionService;
  private final OpsHealthService opsHealthService;

  public OpsQuestionController(QuestionService questionService, OpsHealthService opsHealthService) {
    this.questionService = questionService;
    this.opsHealthService = opsHealthService;
  }

  @GetMapping("/questions")
  @Operation(summary = "Global unresolved questions queue (last 30 days, ordered by importance)", responses = {
      @ApiResponse(responseCode = "200", description = "Page of questions ordered by score"),
      @ApiResponse(responseCode = "400", description = "Invalid pagination parameters", content = @Content),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "403", description = "Authenticated but not an Ops user", content = @Content)
  })
  public QuestionPageResponse listGlobalQueue(
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
    return questionService.listOpsQueue(page, size);
  }

  @GetMapping("/sellers/health")
  @Operation(summary = "Sellers health: one row per seller with a 30-day operational summary (live, read-only)", responses = {
      @ApiResponse(responseCode = "200", description = "Per-seller health rows (billing, open/urgent questions, failed notifications)"),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "403", description = "Authenticated but not an Ops user", content = @Content)
  })
  public List<SellerHealthResponse> sellersHealth() {
    return opsHealthService.sellersHealth();
  }
}

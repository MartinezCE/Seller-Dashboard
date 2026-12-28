package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.dto.CreateQuestionRequest;
import com.hackerrank.challenge.dto.CreateQuestionResponse;
import com.hackerrank.challenge.service.BuyerQuestionRateLimiter;
import com.hackerrank.challenge.service.QuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Public buyer endpoint (no auth): lets a buyer leave a question on an order.
 * Defenses, in evaluation order: 16 KB body limit (413, enforced by a filter
 * before this controller), 10 attempts/minute per IP (429), bean validation
 * (400), duplicate open question (409) and max 5 open questions per order
 * (429, both under a pessimistic lock on the order row). The response never
 * exposes order data.
 */
@RestController
@RequestMapping("/api/buyer")
@Tag(name = "Buyer questions", description = "Public endpoints for buyers (no authentication)")
public class BuyerQuestionController {

  private final QuestionService questionService;
  private final BuyerQuestionRateLimiter rateLimiter;

  public BuyerQuestionController(QuestionService questionService, BuyerQuestionRateLimiter rateLimiter) {
    this.questionService = questionService;
    this.rateLimiter = rateLimiter;
  }

  @PostMapping("/orders/{orderId}/questions")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create a question on an order", responses = {
      @ApiResponse(responseCode = "201", description = "Question created (confirmation only, no order data)"),
      @ApiResponse(responseCode = "400", description = "Invalid text, or item does not belong to the order", content = @Content),
      @ApiResponse(responseCode = "404", description = "Order not found", content = @Content),
      @ApiResponse(responseCode = "409", description = "An identical question is already open", content = @Content),
      @ApiResponse(responseCode = "413", description = "Request body exceeds 16 KB", content = @Content),
      @ApiResponse(responseCode = "429", description = "Too many attempts, or the order already has 5 open questions", content = @Content)
  })
  public CreateQuestionResponse createQuestion(@PathVariable UUID orderId,
      @Valid @RequestBody CreateQuestionRequest request, HttpServletRequest httpRequest) {
    if (rateLimiter.registerAttemptAndIsOverLimit(clientIp(httpRequest))) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
          "Too many attempts. Try again later.");
    }
    return questionService.createQuestion(orderId, request);
  }

  private String clientIp(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      return forwarded.split(",")[0].trim();
    }
    return request.getRemoteAddr();
  }
}

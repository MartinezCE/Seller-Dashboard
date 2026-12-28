package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.dto.AnswerQuestionRequest;
import com.hackerrank.challenge.dto.QuestionPageResponse;
import com.hackerrank.challenge.dto.QuestionResponse;
import com.hackerrank.challenge.dto.UpdateQuestionStatusRequest;
import com.hackerrank.challenge.service.QuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Seller question endpoints (JWT, sellerId from the token). Questions live
 * under their order for reading/answering; the pending queue lists unresolved
 * questions of the last 30 days ordered by importance score. Buyer contact
 * data is never exposed — only the buyer's name.
 */
@RestController
@RequestMapping("/api")
@Validated
@Tag(name = "Questions", description = "Seller question management")
@SecurityRequirement(name = "bearerAuth")
public class QuestionController {

  private final QuestionService questionService;

  public QuestionController(QuestionService questionService) {
    this.questionService = questionService;
  }

  @GetMapping("/orders/{id}/questions")
  @Operation(summary = "List questions of an order", responses = {
      @ApiResponse(responseCode = "200", description = "Questions with score, level and breakdown"),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "404", description = "Order not found (or belongs to another seller)", content = @Content)
  })
  public List<QuestionResponse> listOrderQuestions(@AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id) {
    return questionService.listOrderQuestions(sellerId(jwt), id);
  }

  @GetMapping("/questions")
  @Operation(summary = "Pending questions queue (last 30 days, ordered by importance)", responses = {
      @ApiResponse(responseCode = "200", description = "Page of questions ordered by score"),
      @ApiResponse(responseCode = "400", description = "Invalid pagination parameters", content = @Content),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content)
  })
  public QuestionPageResponse listPendingQuestions(@AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "true") boolean unresolved,
      @RequestParam(defaultValue = "false") boolean urgentOnly,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
    return questionService.listSellerQueue(sellerId(jwt), unresolved, urgentOnly, page, size);
  }

  @PostMapping("/questions/{id}/answers")
  @Operation(summary = "Answer a question (resolves it automatically)", responses = {
      @ApiResponse(responseCode = "200", description = "Question resolved with the answer"),
      @ApiResponse(responseCode = "400", description = "Invalid answer text", content = @Content),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "404", description = "Question not found, belongs to another seller, or older than 30 days", content = @Content),
      @ApiResponse(responseCode = "409", description = "Question already resolved", content = @Content)
  })
  public QuestionResponse answerQuestion(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @Valid @RequestBody AnswerQuestionRequest request) {
    return questionService.answer(sellerId(jwt), id, request.answer());
  }

  @PatchMapping("/questions/{id}/status")
  @Operation(summary = "Resolve a question without answering (body {\"status\":\"RESOLVED\"})", responses = {
      @ApiResponse(responseCode = "200", description = "Question resolved"),
      @ApiResponse(responseCode = "400", description = "Invalid status value", content = @Content),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "404", description = "Question not found, belongs to another seller, or older than 30 days", content = @Content),
      @ApiResponse(responseCode = "409", description = "Question already resolved", content = @Content)
  })
  public QuestionResponse updateStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @Valid @RequestBody UpdateQuestionStatusRequest request) {
    if (request.status() != QuestionStatus.RESOLVED) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Only RESOLVED is supported (questions cannot be reopened)");
    }
    return questionService.resolve(sellerId(jwt), id);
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

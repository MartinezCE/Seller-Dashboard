package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.dto.OrderDetailResponse;
import com.hackerrank.challenge.dto.UpdateOrderStatusRequest;
import com.hackerrank.challenge.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Seller order endpoints. All queries are scoped to the sellerId from the JWT
 * (never taken from the request); a cross-seller order is answered with 404.
 * Responses include the buyer's email ({@code buyerEmail}); this is seller
 * contact data for their own customer and is only ever exposed on these
 * seller-scoped endpoints (never on an Ops-facing response) and never
 * written to logs (see CorrelationIdFilter).
 */
@RestController
@RequestMapping("/api/orders")
@Validated
@Tag(name = "Orders", description = "Seller order management")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

  private final OrderService orderService;

  public OrderController(OrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping
  @Operation(summary = "List orders (paginated by cursor, default last 30 days)", responses = {
      @ApiResponse(responseCode = "200", description = "Page of orders"),
      @ApiResponse(responseCode = "400", description = "Invalid cursor or filters", content = @Content),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content)
  })
  public OrderService.OrderPage listOrders(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) OrderStatus status,
      @Parameter(description = "Case-insensitive partial match on the buyer's name or email, or a prefix match on the order id (scoped to the seller's own buyers/orders)")
      @RequestParam(required = false) @Size(max = 160) String buyer,
      @RequestParam(required = false) OffsetDateTime from,
      @RequestParam(required = false) OffsetDateTime to,
      @RequestParam(required = false) String cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return orderService.listOrders(sellerId(jwt), status, buyer, from, to, cursor, size);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Get an order by id", responses = {
      @ApiResponse(responseCode = "200", description = "Order detail"),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "404", description = "Order not found (or belongs to another seller)", content = @Content)
  })
  public OrderDetailResponse getOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return orderService.getOrder(sellerId(jwt), id);
  }

  @PatchMapping("/{id}/status")
  @Operation(summary = "Change an order status (optimistic locking)", responses = {
      @ApiResponse(responseCode = "200", description = "Order updated"),
      @ApiResponse(responseCode = "400", description = "Invalid status value", content = @Content),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content),
      @ApiResponse(responseCode = "404", description = "Order not found (or belongs to another seller)", content = @Content),
      @ApiResponse(responseCode = "409", description = "Invalid transition or concurrent modification", content = @Content)
  })
  public OrderDetailResponse updateStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @Valid @RequestBody UpdateOrderStatusRequest request) {
    return orderService.updateStatus(sellerId(jwt), id, request.status());
  }

  private UUID sellerId(Jwt jwt) {
    return UUID.fromString(jwt.getClaimAsString("sellerId"));
  }
}

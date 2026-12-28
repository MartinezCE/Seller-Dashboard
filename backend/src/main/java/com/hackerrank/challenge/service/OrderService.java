package com.hackerrank.challenge.service;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.dto.OrderDetailResponse;
import com.hackerrank.challenge.dto.OrderSummaryResponse;
import com.hackerrank.challenge.mapper.OrderMapper;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Order queries and the status state machine. Every query is scoped to the
 * sellerId from the JWT; a cross-seller order is answered with 404 (never 403,
 * to avoid leaking existence). Status transitions are validated here and use
 * optimistic locking via the version column (conflict -> 409).
 */
@Service
public class OrderService {

  static final int DEFAULT_PAGE_SIZE = 20;
  static final int MAX_PAGE_SIZE = 100;
  static final int DEFAULT_WINDOW_DAYS = 30;

  private final OrderRepository orderRepository;
  private final OrderMapper orderMapper;
  private final QuestionRepository questionRepository;

  public OrderService(OrderRepository orderRepository, OrderMapper orderMapper,
      QuestionRepository questionRepository) {
    this.orderRepository = orderRepository;
    this.orderMapper = orderMapper;
    this.questionRepository = questionRepository;
  }

  @Transactional(readOnly = true)
  public OrderPage listOrders(UUID sellerId, OrderStatus status, String buyer,
      OffsetDateTime from, OffsetDateTime to, String cursor, int size) {
    OffsetDateTime effectiveTo = (to != null) ? to : OffsetDateTime.now();
    OffsetDateTime effectiveFrom = (from != null) ? from : effectiveTo.minusDays(DEFAULT_WINDOW_DAYS);
    int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

    OffsetDateTime cursorCreatedAt = null;
    UUID cursorId = null;
    if (cursor != null && !cursor.isBlank()) {
      try {
        String[] parts = decodeCursor(cursor);
        cursorCreatedAt = OffsetDateTime.parse(parts[0]);
        cursorId = UUID.fromString(parts[1]);
      } catch (IllegalArgumentException | java.time.format.DateTimeParseException ex) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
      }
    }

    String buyerSearch = escapeLikePattern(buyer);

    List<Order> orders = orderRepository.findPageBySeller(
        sellerId, status, buyerSearch, effectiveFrom, effectiveTo,
        cursorCreatedAt, cursorId, PageRequest.of(0, pageSize + 1));

    boolean hasMore = orders.size() > pageSize;
    List<Order> page = hasMore ? orders.subList(0, pageSize) : orders;
    String nextCursor = hasMore
        ? encodeCursor(page.get(page.size() - 1).getCreatedAt(), page.get(page.size() - 1).getId())
        : null;

    long totalCount = orderRepository.countBySeller(sellerId, status, buyerSearch, effectiveFrom, effectiveTo);

    // Single extra query (IN clause) for the whole page instead of one
    // per-order check, so flagging hasOpenQuestions never causes N+1.
    List<UUID> orderIds = page.stream().map(Order::getId).toList();
    Set<UUID> ordersWithOpenQuestions = orderIds.isEmpty()
        ? Set.of()
        : Set.copyOf(questionRepository.findOrderIdsWithOpenQuestions(sellerId, orderIds));

    List<OrderSummaryResponse> summaries = page.stream()
        .map(order -> withHasOpenQuestions(orderMapper.toSummary(order),
            ordersWithOpenQuestions.contains(order.getId())))
        .toList();

    return new OrderPage(summaries, nextCursor, totalCount);
  }

  private OrderSummaryResponse withHasOpenQuestions(OrderSummaryResponse summary, boolean hasOpenQuestions) {
    return new OrderSummaryResponse(
        summary.id(),
        summary.buyerId(),
        summary.buyerName(),
        summary.buyerEmail(),
        summary.status(),
        summary.currency(),
        summary.totalArs(),
        summary.itemCount(),
        summary.createdAt(),
        hasOpenQuestions);
  }

  @Transactional(readOnly = true)
  public OrderDetailResponse getOrder(UUID sellerId, UUID orderId) {
    Order order = orderRepository.findByIdAndSellerId(orderId, sellerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    return orderMapper.toDetail(order);
  }

  @Transactional
  public OrderDetailResponse updateStatus(UUID sellerId, UUID orderId, OrderStatus newStatus) {
    Order order = orderRepository.findByIdAndSellerId(orderId, sellerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    try {
      order.transitionTo(newStatus);
      orderRepository.flush();
    } catch (IllegalStateException ex) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
    } catch (ObjectOptimisticLockingFailureException ex) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "The order was modified concurrently. Reload and retry.");
    }
    return orderMapper.toDetail(order);
  }

  private String encodeCursor(OffsetDateTime createdAt, UUID id) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString((createdAt + "|" + id).getBytes());
  }

  private String[] decodeCursor(String cursor) {
    String decoded = new String(Base64.getUrlDecoder().decode(cursor));
    String[] parts = decoded.split("\\|");
    if (parts.length != 2) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
    }
    return parts;
  }

  /**
   * Escapes LIKE wildcards ({@code %}, {@code _}) and the escape character
   * itself ({@code \}) in free-text search input, so a buyer search is always
   * treated as literal substring matching (never as a user-controlled
   * wildcard pattern). The same escaped term is also matched as a prefix of
   * the order id in OrderRepository#findPageBySeller, so pasting the short
   * order code shown in the table also works. Returns null for blank input
   * so the query's "no filter" branch applies.
   */
  private String escapeLikePattern(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    return text.trim()
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_");
  }

  /**
   * {@code totalCount} is the number of orders matching the current filters
   * (status/buyer/date range), ignoring the cursor — i.e. the total across
   * all pages, not just this one. Added alongside the existing cursor
   * fields without removing them, so existing clients relying on
   * {@code orders}/{@code nextCursor} are unaffected.
   */
  public record OrderPage(List<OrderSummaryResponse> orders, String nextCursor, long totalCount) {
  }
}

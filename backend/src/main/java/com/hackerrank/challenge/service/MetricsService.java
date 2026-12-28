package com.hackerrank.challenge.service;

import com.hackerrank.challenge.config.CacheConfig;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.dto.PriorityLevel;
import com.hackerrank.challenge.dto.QuestionMetricsResponse;
import com.hackerrank.challenge.dto.RevenueMetricsResponse;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.service.scoring.QuestionPriorityService;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Seller metrics.
 *
 * Revenue: 7-day blocks counted backwards from today (current week vs previous
 * week, % variation and a 6-week series). Billing counts orders in
 * PAID/PREPARING/SHIPPED/DELIVERED by creation date. Cached per seller for 5
 * minutes (Caffeine): billing tolerates that delay, so the response exposes
 * its calculation timestamp. The % variation is null when the previous week
 * billed 0.
 *
 * Questions: always live (never cached) over the last 30 days — the unresolved
 * backlog must reflect changes immediately. Counts/averages are aggregated in
 * the database; the "urgent" flag requires the on-the-fly score, so it is
 * computed in code reusing the scoring service.
 */
@Service
public class MetricsService {

  static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Argentina/Buenos_Aires");
  static final int SERIES_WEEKS = 6;
  static final int QUESTIONS_WINDOW_DAYS = 30;
  static final Set<OrderStatus> BILLING_STATUSES = EnumSet.of(
      OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

  private final OrderRepository orderRepository;
  private final QuestionRepository questionRepository;
  private final QuestionPriorityService priorityService;

  public MetricsService(OrderRepository orderRepository, QuestionRepository questionRepository,
      QuestionPriorityService priorityService) {
    this.orderRepository = orderRepository;
    this.questionRepository = questionRepository;
    this.priorityService = priorityService;
  }

  /**
   * Revenue metrics, cached per seller for 5 minutes (see CacheConfig). No
   * eviction on order status changes: the dashboard accepts up to 5 minutes of
   * staleness, documented by the calculation timestamp in the response.
   */
  @Cacheable(cacheNames = CacheConfig.REVENUE_METRICS_CACHE, key = "#sellerId")
  @Transactional(readOnly = true)
  public RevenueMetricsResponse revenueMetrics(UUID sellerId) {
    OffsetDateTime now = OffsetDateTime.now();
    LocalDate today = now.atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
    LocalDate currentWeekStart = today.minusDays(6);
    OffsetDateTime windowFrom = currentWeekStart.minusWeeks(SERIES_WEEKS - 1L)
        .atStartOfDay(BUSINESS_ZONE).toOffsetDateTime();
    OffsetDateTime windowTo = today.plusDays(1).atStartOfDay(BUSINESS_ZONE).toOffsetDateTime();

    List<OrderRepository.OrderRevenueRow> rows = orderRepository.sumRevenuePerOrder(
        sellerId, windowFrom, windowTo, List.copyOf(BILLING_STATUSES));

    // Fold each order row into its 7-day bucket (index 0 = oldest week).
    BigDecimal[] revenueByWeek = new BigDecimal[SERIES_WEEKS];
    long[] countByWeek = new long[SERIES_WEEKS];
    for (int i = 0; i < SERIES_WEEKS; i++) {
      revenueByWeek[i] = BigDecimal.ZERO;
    }
    for (OrderRepository.OrderRevenueRow row : rows) {
      LocalDate orderDate = row.getCreatedAt().atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
      long daysBack = java.time.temporal.ChronoUnit.DAYS.between(orderDate, today);
      if (daysBack < 0 || daysBack >= SERIES_WEEKS * 7L) {
        continue;
      }
      int weekIndex = (int) (daysBack / 7);
      revenueByWeek[weekIndex] = revenueByWeek[weekIndex].add(row.getTotal());
      countByWeek[weekIndex]++;
    }

    List<RevenueMetricsResponse.WeeklyRevenuePoint> series = new ArrayList<>();
    for (int weekIndex = SERIES_WEEKS - 1; weekIndex >= 0; weekIndex--) {
      LocalDate weekStart = today.minusDays(weekIndex * 7L + 6);
      LocalDate weekEnd = today.minusDays(weekIndex * 7L);
      series.add(new RevenueMetricsResponse.WeeklyRevenuePoint(
          weekStart, weekEnd, revenueByWeek[weekIndex], countByWeek[weekIndex]));
    }

    BigDecimal currentWeek = revenueByWeek[0];
    BigDecimal previousWeek = revenueByWeek[1];
    BigDecimal variation = null;
    if (previousWeek.compareTo(BigDecimal.ZERO) > 0) {
      variation = currentWeek.subtract(previousWeek)
          .multiply(BigDecimal.valueOf(100))
          .divide(previousWeek, 2, RoundingMode.HALF_UP);
    }

    return new RevenueMetricsResponse(
        currentWeek,
        countByWeek[0],
        previousWeek,
        countByWeek[1],
        variation,
        now,
        series);
  }

  /**
   * Live question metrics over the last 30 days. Aggregations run in the
   * database; the urgent count is computed in code because it needs the score.
   */
  @Transactional(readOnly = true)
  public QuestionMetricsResponse questionMetrics(UUID sellerId) {
    OffsetDateTime now = OffsetDateTime.now();
    OffsetDateTime windowStart = now.minusDays(QUESTIONS_WINDOW_DAYS);

    List<Question> open = questionRepository.findBySellerIdAndStatusAndCreatedAtAfter(
        sellerId, QuestionStatus.OPEN, windowStart);
    // Urgency needs the on-the-fly score (waiting time + order total/status):
    // load the orders with their items and score in code.
    Map<UUID, Order> ordersById = new HashMap<>();
    orderRepository.findAllByIdWithItems(
        open.stream().map(Question::getOrderId).distinct().toList())
        .forEach(o -> ordersById.put(o.getId(), o));
    long urgentCount = open.stream()
        .map(q -> priorityService.score(q, ordersById.get(q.getOrderId()), now).level())
        .filter(level -> level == PriorityLevel.HIGH || level == PriorityLevel.CRITICAL)
        .count();

    OffsetDateTime oldestOpenAt = questionRepository.findOldestOpenCreatedAt(sellerId, windowStart);
    Long oldestAgeHours = oldestOpenAt != null
        ? Duration.between(oldestOpenAt, now).toHours()
        : null;
    Double avgResponseSeconds = questionRepository.avgResponseTimeSeconds(sellerId, windowStart);

    return new QuestionMetricsResponse(
        open.size(),
        urgentCount,
        oldestOpenAt,
        oldestAgeHours,
        avgResponseSeconds,
        QUESTIONS_WINDOW_DAYS,
        now);
  }
}

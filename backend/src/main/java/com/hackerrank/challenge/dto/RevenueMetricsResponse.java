package com.hackerrank.challenge.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Revenue metrics for the seller dashboard: current 7-day block vs the
 * previous one, the % variation (null when the previous week billed 0) and a
 * 6-week historical series (oldest first). Computed at {@code calculatedAt};
 * the response is cached per seller for 5 minutes.
 */
public record RevenueMetricsResponse(
    BigDecimal currentWeekRevenueArs,
    long currentWeekOrderCount,
    BigDecimal previousWeekRevenueArs,
    long previousWeekOrderCount,
    BigDecimal variationPercentage,
    OffsetDateTime calculatedAt,
    List<WeeklyRevenuePoint> weeklySeries) {

  /** One point of the 6-week billing series: 7-day block totals. */
  public record WeeklyRevenuePoint(
      LocalDate weekStart,
      LocalDate weekEnd,
      BigDecimal revenueArs,
      long orderCount) {
  }
}

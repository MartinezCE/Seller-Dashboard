package com.hackerrank.challenge.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One row of the Ops sellers health view: a per-seller operational summary
 * over the last 30 days. Read-only, computed live (never cached) so the
 * unresolved backlog reflects changes immediately. Never includes buyer
 * contact data.
 *
 * {@code revenueVariationPercentage} compares the current 7-day block vs the
 * previous 7-day block (same formula/criterion as the Métricas revenue
 * variation, independent of the 30-day window used by the other fields of
 * this row); {@code null} when the previous 7-day block billed 0.
 */
public record SellerHealthResponse(
        UUID sellerId,
        String sellerName,
        long ordersLast30Days,
        long openQuestions,
        long urgentOpenQuestions,
        Long oldestOpenQuestionAgeHours,
        BigDecimal billedRevenueLast30DaysArs,
        long failedNotifications,
        BigDecimal revenueVariationPercentage,
        OffsetDateTime calculatedAt) {
}

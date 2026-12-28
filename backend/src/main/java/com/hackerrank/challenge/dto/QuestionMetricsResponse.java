package com.hackerrank.challenge.dto;

import java.time.OffsetDateTime;

/**
 * Live (never cached) question metrics over the last 30 days: unresolved
 * backlog size, how many are urgent (HIGH/CRITICAL — computed with the scoring
 * service), the age of the oldest unresolved question and the average response
 * time of the answered ones (seconds, null when none was answered).
 */
public record QuestionMetricsResponse(
    long unresolvedCount,
    long urgentCount,
    OffsetDateTime oldestUnresolvedAt,
    Long oldestUnresolvedAgeHours,
    Double averageResponseTimeSeconds,
    int windowDays,
    OffsetDateTime calculatedAt) {
}

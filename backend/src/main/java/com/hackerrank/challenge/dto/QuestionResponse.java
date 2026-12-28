package com.hackerrank.challenge.dto;

import com.hackerrank.challenge.domain.QuestionStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Question as seen by the seller (and Ops). Shows the buyer's name but never
 * contact data (email/phone). Score, level and breakdown are computed on the
 * fly by the scoring service. {@code sellerName} is only populated for the
 * Ops global queue (null for a seller's own queue, which is implicitly a
 * single seller and doesn't need it).
 */
public record QuestionResponse(
        UUID id,
        UUID orderId,
        UUID orderItemId,
        String orderItemTitle,
        String buyerName,
        String sellerName,
        String text,
        String answer,
        QuestionStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime answeredAt,
        int score,
        PriorityLevel level,
        ScoreBreakdown breakdown) {
}

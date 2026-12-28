package com.hackerrank.challenge.dto;

import com.hackerrank.challenge.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * {@code buyerEmail} is only ever returned here (seller-scoped order
 * endpoints); it must never be added to an Ops-facing response (see
 * QuestionResponse, which deliberately omits buyer contact data) and must
 * never be written to application logs.
 */
public record OrderSummaryResponse(
        UUID id,
        UUID buyerId,
        String buyerName,
        String buyerEmail,
        OrderStatus status,
        String currency,
        BigDecimal totalArs,
        int itemCount,
        OffsetDateTime createdAt,
        boolean hasOpenQuestions) {
}

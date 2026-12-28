package com.hackerrank.challenge.dto;

import com.hackerrank.challenge.domain.QuestionStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Minimal confirmation for the public buyer endpoint. Never includes order
 * data (amounts, buyer contact, products) on purpose: the endpoint is public
 * and must not leak order details.
 */
public record CreateQuestionResponse(
    UUID id,
    QuestionStatus status,
    OffsetDateTime createdAt) {
}

package com.hackerrank.challenge.dto;

import java.util.List;

/**
 * Offset-based page for question queues (seller pending queue, Ops global
 * queue). Ordered by importance score descending, ties broken by oldest first.
 */
public record QuestionPageResponse(
    List<QuestionResponse> questions,
    int page,
    int size,
    long total) {
}

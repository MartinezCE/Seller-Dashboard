package com.hackerrank.challenge.service.notification;

import java.util.UUID;

/**
 * Domain event published at question creation time (first score evaluation)
 * when the computed level is HIGH or CRITICAL. Consumed after the transaction
 * commits by the notification listener. Carries only references — the listener
 * reloads the question and recomputes the score.
 */
public record QuestionEscalatedEvent(UUID questionId, UUID sellerId) {
}

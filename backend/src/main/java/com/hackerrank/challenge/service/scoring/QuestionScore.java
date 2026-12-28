package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.dto.PriorityLevel;
import com.hackerrank.challenge.dto.ScoreBreakdown;

/**
 * Result of scoring one question: total 0-100, the derived level and the
 * per-rule breakdown (whose parts sum exactly to the total).
 */
public record QuestionScore(int score, PriorityLevel level, ScoreBreakdown breakdown) {
}

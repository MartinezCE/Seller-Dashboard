package com.hackerrank.challenge.dto;

import com.hackerrank.challenge.domain.QuestionStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateQuestionStatusRequest(@NotNull QuestionStatus status) {
}

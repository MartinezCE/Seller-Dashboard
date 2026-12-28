package com.hackerrank.challenge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Input for the public buyer endpoint. The text is validated against control
 * characters in the service (not here) because Bean Validation regex would
 * need to allow \n and \t explicitly; the service keeps the rule in one place
 * and persists the text exactly as received.
 */
public record CreateQuestionRequest(
    UUID orderItemId,
    @NotBlank @Size(max = 2000) String text) {
}

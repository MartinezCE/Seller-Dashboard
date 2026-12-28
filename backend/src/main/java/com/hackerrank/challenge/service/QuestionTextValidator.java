package com.hackerrank.challenge.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Validation for free text written by buyers (untrusted input).
 *
 * Rules: not blank, at most 2000 chars, and no control characters other than
 * \n and \t. The text is <b>persisted exactly as received</b> — never
 * modified, truncated or "sanitized" here. Safety happens when rendering:
 * the frontend escapes it (React text nodes, never dangerouslySetInnerHTML).
 *
 * Normalization (trim + collapse inner whitespace + lowercase) is used only
 * for the duplicate check, so "Hola" and " hola " count as the same question.
 */
@Component
public class QuestionTextValidator {

  public static final int MAX_LENGTH = 2000;

  public void validate(String text) {
    if (text == null || text.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question text must not be empty");
    }
    if (text.length() > MAX_LENGTH) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Question text must be at most " + MAX_LENGTH + " characters");
    }
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '\n' || c == '\t') {
        continue;
      }
      if (Character.isISOControl(c)) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Question text contains unsupported control characters");
      }
    }
  }

  /**
   * Trim + collapse inner whitespace runs to a single space + lowercase.
   * Accent-insensitive folding is intentionally not done here: the duplicate
   * check is per-order and exact modulo case/whitespace, which is enough to
   * stop copy-paste retries.
   */
  public String normalize(String text) {
    return text.strip().replaceAll("\\s+", " ").toLowerCase();
  }
}

package com.hackerrank.challenge.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for the buyer text validation: blank/over-length/control chars
 * are rejected, the text is otherwise persisted exactly as written (never
 * sanitized), and normalization is used only for the duplicate check.
 */
class QuestionTextValidatorTest {

  private final QuestionTextValidator validator = new QuestionTextValidator();

  @Test
  void rejectsBlankNullAndOverLength() {
    assertThatThrownBy(() -> validator.validate(null))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> validator.validate("   "))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> validator.validate("x".repeat(2001)))
        .isInstanceOf(ResponseStatusException.class);
    validator.validate("x".repeat(2000)); // boundary is accepted
  }

  @Test
  void rejectsControlCharactersExceptNewlineAndTab() {
    assertThatThrownBy(() -> validator.validate("holamundo"))
        .isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("control");
    assertThatThrownBy(() -> validator.validate("holamundo"))
        .isInstanceOf(ResponseStatusException.class);

    validator.validate("hola\nmundo\t!");
  }

  @Test
  void normalizeTrimsFoldsWhitespaceAndLowercases() {
    assertThat(validator.normalize("  Hola   MUNDO \n cómo va ")).isEqualTo("hola mundo cómo va");
  }
}

package com.hackerrank.challenge.service.scoring;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.Question;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Complaint keywords: 30 points if the question text contains any of the
 * complaint phrases ("no llegó", "reembolso", "roto", "cancelar", "reclamo").
 * Matching is whole-phrase, case-insensitive and accent-insensitive (the text
 * is NFD-normalized and diacritics are stripped before matching, so "REEMBOLSO"
 * and "reembolsó" both match).
 */
@Component
public class ComplaintKeywordPriorityStrategy implements QuestionPriorityStrategy {

  static final int POINTS = 30;

  private static final List<String> KEYWORDS = List.of(
      "no llego", "reembolso", "roto", "cancelar", "reclamo");

  private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

  @Override
  public String key() {
    return "complaintKeyword";
  }

  @Override
  public int score(Question question, Order order, BigDecimal orderTotalArs, OffsetDateTime now) {
    String normalized = normalize(question.getQuestionText());
    for (String keyword : KEYWORDS) {
      if (Pattern.compile("\\b" + Pattern.quote(keyword) + "\\b").matcher(normalized).find()) {
        return POINTS;
      }
    }
    return 0;
  }

  private String normalize(String text) {
    String nfd = Normalizer.normalize(text, Normalizer.Form.NFD);
    return DIACRITICS.matcher(nfd).replaceAll("").toLowerCase();
  }
}

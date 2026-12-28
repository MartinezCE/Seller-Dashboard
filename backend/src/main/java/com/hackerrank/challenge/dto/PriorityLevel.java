package com.hackerrank.challenge.dto;

/**
 * Priority bands for an unresolved question, derived from the 0-100 score:
 * LOW 0-24, MEDIUM 25-49, HIGH 50-74, CRITICAL 75+.
 */
public enum PriorityLevel {
  LOW,
  MEDIUM,
  HIGH,
  CRITICAL;

  public static PriorityLevel fromScore(int score) {
    if (score >= 75) {
      return CRITICAL;
    }
    if (score >= 50) {
      return HIGH;
    }
    if (score >= 25) {
      return MEDIUM;
    }
    return LOW;
  }
}

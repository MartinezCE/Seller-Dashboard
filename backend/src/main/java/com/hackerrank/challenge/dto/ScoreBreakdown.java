package com.hackerrank.challenge.dto;

/**
 * Points contributed by each scoring rule. The sum of the parts always equals
 * the total score exposed alongside; names are stable because the frontend
 * renders this breakdown.
 */
public record ScoreBreakdown(
    int waiting,
    int orderValue,
    int complaintKeyword,
    int orderStatus) {

  public int total() {
    return waiting + orderValue + complaintKeyword + orderStatus;
  }
}

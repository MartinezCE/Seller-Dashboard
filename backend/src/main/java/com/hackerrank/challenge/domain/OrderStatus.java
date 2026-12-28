package com.hackerrank.challenge.domain;

/**
 * Order lifecycle: CREATED -> PAID -> PREPARING -> SHIPPED -> DELIVERED;
 * CANCELLED only allowed before SHIPPED; RETURNED only allowed after DELIVERED.
 * Transition rules are enforced in the service layer (starting Hito 3).
 */
public enum OrderStatus {
  CREATED,
  PAID,
  PREPARING,
  SHIPPED,
  DELIVERED,
  CANCELLED,
  RETURNED
}

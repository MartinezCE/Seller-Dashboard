package com.hackerrank.challenge.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory rate limiter for the public buyer question endpoint: at most 10
 * attempts per minute per client IP (every attempt counts, not only accepted
 * questions, so a script hammering invalid payloads is also throttled). State
 * is lost on restart, acceptable for this deployment model.
 */
@Component
public class BuyerQuestionRateLimiter {

  static final int MAX_ATTEMPTS = 10;
  static final long WINDOW_SECONDS = 60;

  private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();
  private final Clock clock;

  public BuyerQuestionRateLimiter() {
    this(Clock.systemUTC());
  }

  BuyerQuestionRateLimiter(Clock clock) {
    this.clock = clock;
  }

  /**
   * Registers one attempt for the key and returns true when the key is over
   * the limit (the caller answers 429 for that attempt).
   */
  public boolean registerAttemptAndIsOverLimit(String key) {
    Deque<Instant> deque = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
    synchronized (deque) {
      evictExpired(deque);
      deque.addLast(Instant.now(clock));
      return deque.size() > MAX_ATTEMPTS;
    }
  }

  public void reset(String key) {
    attempts.remove(key);
  }

  private void evictExpired(Deque<Instant> deque) {
    Instant cutoff = Instant.now(clock).minusSeconds(WINDOW_SECONDS);
    while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
      deque.pollFirst();
    }
  }
}

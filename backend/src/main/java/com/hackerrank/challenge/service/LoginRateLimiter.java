package com.hackerrank.challenge.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory rate limiter for failed login attempts: at most 5 failures per
 * 15-minute sliding window per email+IP key. State is lost on restart, which
 * is acceptable for this deployment model.
 */
@Component
public class LoginRateLimiter {

  static final int MAX_FAILED_ATTEMPTS = 5;
  static final long WINDOW_SECONDS = 15 * 60;

  private final Map<String, Deque<Instant>> failedAttempts = new ConcurrentHashMap<>();
  private final Clock clock;

  public LoginRateLimiter() {
    this(Clock.systemUTC());
  }

  LoginRateLimiter(Clock clock) {
    this.clock = clock;
  }

  public boolean isBlocked(String key) {
    Deque<Instant> attempts = failedAttempts.get(key);
    if (attempts == null) {
      return false;
    }
    synchronized (attempts) {
      evictExpired(attempts);
      return attempts.size() >= MAX_FAILED_ATTEMPTS;
    }
  }

  public void recordFailure(String key) {
    Deque<Instant> attempts = failedAttempts.computeIfAbsent(key, k -> new ArrayDeque<>());
    synchronized (attempts) {
      evictExpired(attempts);
      attempts.addLast(Instant.now(clock));
    }
  }

  public void reset(String key) {
    failedAttempts.remove(key);
  }

  private void evictExpired(Deque<Instant> attempts) {
    Instant cutoff = Instant.now(clock).minusSeconds(WINDOW_SECONDS);
    while (!attempts.isEmpty() && attempts.peekFirst().isBefore(cutoff)) {
      attempts.pollFirst();
    }
  }
}

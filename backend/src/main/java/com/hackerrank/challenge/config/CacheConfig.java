package com.hackerrank.challenge.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Caffeine cache for the revenue metrics only (5 minute TTL, keyed by
 * sellerId). Billing tolerates up to 5 minutes of delay; the questions
 * backlog must reflect changes immediately, so it is never cached.
 */
@Configuration
@EnableCaching
public class CacheConfig {

  public static final String REVENUE_METRICS_CACHE = "revenueMetrics";

  @Bean
  public CacheManager cacheManager() {
    CaffeineCacheManager cacheManager = new CaffeineCacheManager(REVENUE_METRICS_CACHE);
    cacheManager.setCaffeine(Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(5))
        .maximumSize(1_000));
    return cacheManager;
  }
}

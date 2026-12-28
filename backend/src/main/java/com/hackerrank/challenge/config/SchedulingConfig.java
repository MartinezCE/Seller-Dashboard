package com.hackerrank.challenge.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Scheduled} jobs (notification reevaluation/retry every
 * minute).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}

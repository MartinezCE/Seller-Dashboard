package com.hackerrank.challenge.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Correlation id for every request: reads {@code X-Correlation-Id} from the
 * incoming headers (or generates one), echoes it back on the response and
 * puts it in the logging MDC so every log line of the request carries it.
 * Never logs request parameters or bodies — only the id, method and path
 * shape live in the log pattern.
 * <p>
 * Runs at the highest precedence so even responses written by other early
 * filters (413 from {@link PayloadSizeLimitFilter}) carry the header, and the
 * MDC value also appears in Spring Security logs (401/403) even though the
 * security filter chain runs first.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

  public static final String HEADER = "X-Correlation-Id";
  public static final String MDC_KEY = "correlationId";

  /** Accept reasonable client-supplied ids only; anything else is replaced. */
  private static final Pattern SAFE_ID = Pattern.compile("^[\\w.:-]{8,128}$");

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain filterChain) throws ServletException, IOException {
    String correlationId = resolve(request.getHeader(HEADER));
    response.setHeader(HEADER, correlationId);
    MDC.put(MDC_KEY, correlationId);
    try {
      filterChain.doFilter(request, response);
    } finally {
      MDC.remove(MDC_KEY);
    }
  }

  private String resolve(String incoming) {
    if (incoming != null && SAFE_ID.matcher(incoming).matches()) {
      return incoming;
    }
    return UUID.randomUUID().toString();
  }
}

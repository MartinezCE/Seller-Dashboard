package com.hackerrank.challenge.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;

/**
 * Rejects oversized bodies on the public buyer endpoint before any parsing or
 * business work: requests with a declared Content-Length over 16 KB get a 413.
 * A declared length is always present for JSON bodies in this environment
 * (the servlet container requires it or uses chunked transfer with its own
 * limits). Runs right after {@link CorrelationIdFilter} so the 413 response
 * still carries the correlation id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class PayloadSizeLimitFilter extends OncePerRequestFilter {

  static final long MAX_CONTENT_LENGTH_BYTES = 16L * 1024L;

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith("/api/buyer/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain filterChain) throws ServletException, IOException {
    if (request.getContentLengthLong() > MAX_CONTENT_LENGTH_BYTES) {
      ProblemDetail problem = ProblemDetail.forStatusAndDetail(
          HttpStatus.PAYLOAD_TOO_LARGE, "Request body exceeds the 16 KB limit");
      problem.setTitle("Payload too large");
      problem.setType(URI.create("about:blank"));
      response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
      response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
      objectMapper.writeValue(response.getWriter(), problem);
      return;
    }
    filterChain.doFilter(request, response);
  }
}

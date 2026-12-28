package com.hackerrank.challenge.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.util.stream.Collectors;

/**
 * Centralized API error handling. Every error is returned as a ProblemDetail
 * (RFC 7807).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
    String detail = ex.getBindingResult().getFieldErrors().stream()
        .map(error -> error.getField() + ": " + error.getDefaultMessage())
        .collect(Collectors.joining("; "));
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    problem.setTitle("Invalid request body");
    problem.setType(URI.create("about:blank"));
    return problem;
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ProblemDetail handleResponseStatus(ResponseStatusException ex) {
    String detail = ex.getReason() != null ? ex.getReason() : "Request failed";
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.getStatusCode(), detail);
    problem.setTitle(HttpStatus.valueOf(ex.getStatusCode().value()).getReasonPhrase());
    problem.setType(URI.create("about:blank"));
    return problem;
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ProblemDetail handleNoResource(NoResourceFoundException ex) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(
        HttpStatus.NOT_FOUND, "Resource not found");
    problem.setTitle("Not found");
    problem.setType(URI.create("about:blank"));
    return problem;
  }

  @ExceptionHandler(Exception.class)
  public ProblemDetail handleUnexpected(Exception ex) throws Exception {
    // Method-security denials (@PreAuthorize) must keep flowing to Spring
    // Security so they are answered as 403, not swallowed as a 500.
    if (ex instanceof org.springframework.security.access.AccessDeniedException) {
      throw ex;
    }
    log.error("Unexpected error", ex);
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(
        HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected internal error");
    problem.setTitle("Internal error");
    problem.setType(URI.create("about:blank"));
    return problem;
  }
}

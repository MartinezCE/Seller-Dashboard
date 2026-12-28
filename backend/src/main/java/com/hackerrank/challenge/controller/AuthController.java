package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.dto.LoginRequest;
import com.hackerrank.challenge.dto.TokenResponse;
import com.hackerrank.challenge.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Login and token issuance")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/tokens")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create a session token (login)", responses = {
      @ApiResponse(responseCode = "201", description = "Token issued"),
      @ApiResponse(responseCode = "400", description = "Invalid request body", content = @Content),
      @ApiResponse(responseCode = "401", description = "Invalid credentials", content = @Content),
      @ApiResponse(responseCode = "429", description = "Too many failed attempts (5 per 15 min per email+IP)", content = @Content)
  })
  public TokenResponse createToken(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
    String clientIp = clientIp(httpRequest);
    return authService.login(request, clientIp);
  }

  private String clientIp(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      return forwarded.split(",")[0].trim();
    }
    return request.getRemoteAddr();
  }
}

package com.hackerrank.challenge.service;

import com.hackerrank.challenge.domain.AppUser;
import com.hackerrank.challenge.dto.LoginRequest;
import com.hackerrank.challenge.dto.TokenResponse;
import com.hackerrank.challenge.repository.AppUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Login flow: rate limit (5 failed attempts per 15 minutes per email+IP),
 * credential check and token issuance.
 */
@Service
public class AuthService {

  private final AppUserRepository appUserRepository;
  private final PasswordEncoder passwordEncoder;
  private final TokenService tokenService;
  private final LoginRateLimiter rateLimiter;

  public AuthService(AppUserRepository appUserRepository, PasswordEncoder passwordEncoder,
      TokenService tokenService, LoginRateLimiter rateLimiter) {
    this.appUserRepository = appUserRepository;
    this.passwordEncoder = passwordEncoder;
    this.tokenService = tokenService;
    this.rateLimiter = rateLimiter;
  }

  public TokenResponse login(LoginRequest request, String clientIp) {
    String email = request.email().trim().toLowerCase();
    String key = email + "|" + clientIp;

    if (rateLimiter.isBlocked(key)) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
          "Too many failed login attempts. Try again later.");
    }

    AppUser user = appUserRepository.findByEmail(email)
        .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
        .orElse(null);

    if (user == null) {
      rateLimiter.recordFailure(key);
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    }

    rateLimiter.reset(key);
    String token = tokenService.issueToken(user);
    return new TokenResponse(token, "Bearer", TokenService.EXPIRATION_HOURS * 3600);
  }
}

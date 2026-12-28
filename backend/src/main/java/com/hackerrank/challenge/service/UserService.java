package com.hackerrank.challenge.service;

import com.hackerrank.challenge.domain.AppUser;
import com.hackerrank.challenge.repository.AppUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Login user lookups. Kept separate from {@link AuthService} (which only
 * handles the login flow) so controllers never query
 * {@code AppUserRepository} directly.
 */
@Service
public class UserService {

  private final AppUserRepository appUserRepository;

  public UserService(AppUserRepository appUserRepository) {
    this.appUserRepository = appUserRepository;
  }

  /**
   * Resolves the authenticated user from the JWT subject (the user id). A
   * missing user (e.g. deleted after the token was issued) is treated as
   * unauthorized rather than not-found, since the caller already presented a
   * validly-signed token.
   */
  @Transactional(readOnly = true)
  public AppUser findAuthenticatedUser(UUID userId) {
    return appUserRepository.findById(userId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
  }
}

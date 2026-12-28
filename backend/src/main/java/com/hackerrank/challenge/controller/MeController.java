package com.hackerrank.challenge.controller;

import com.hackerrank.challenge.domain.AppUser;
import com.hackerrank.challenge.dto.CurrentUserResponse;
import com.hackerrank.challenge.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Protected sample endpoint: returns the authenticated user, with role and
 * sellerId derived exclusively from the JWT claims.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Session", description = "Authenticated session info")
public class MeController {

  private final UserService userService;

  public MeController(UserService userService) {
    this.userService = userService;
  }

  @GetMapping("/me")
  @Operation(summary = "Get the authenticated user", security = @SecurityRequirement(name = "bearerAuth"), responses = {
      @ApiResponse(responseCode = "200", description = "Current user"),
      @ApiResponse(responseCode = "401", description = "Missing or invalid token", content = @Content)
  })
  public CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
    UUID userId = UUID.fromString(jwt.getSubject());
    AppUser user = userService.findAuthenticatedUser(userId);
    return new CurrentUserResponse(user.getId(), user.getEmail(), user.getRole().name(), user.getSellerId());
  }
}

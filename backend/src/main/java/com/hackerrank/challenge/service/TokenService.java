package com.hackerrank.challenge.service;

import com.hackerrank.challenge.domain.AppUser;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Issues HS256 JWTs with 1 hour expiration. Carries role and sellerId claims;
 * the sellerId is always derived from this token, never from request input.
 */
@Service
public class TokenService {

  static final long EXPIRATION_HOURS = 1;

  private final JwtEncoder jwtEncoder;

  public TokenService(JwtEncoder jwtEncoder) {
    this.jwtEncoder = jwtEncoder;
  }

  public String issueToken(AppUser user) {
    Instant now = Instant.now();
    JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
        .subject(user.getId().toString())
        .issuedAt(now)
        .expiresAt(now.plus(EXPIRATION_HOURS, ChronoUnit.HOURS))
        .claim("role", user.getRole().name());
    if (user.getSellerId() != null) {
      claims.claim("sellerId", user.getSellerId().toString());
    }
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
  }
}

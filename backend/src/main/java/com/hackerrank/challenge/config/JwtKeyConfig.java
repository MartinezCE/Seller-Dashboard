package com.hackerrank.challenge.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * HS256 signing key for JWTs. Uses APP_JWT_SECRET when configured; otherwise
 * generates a random key at startup (valid for demo, tokens do not survive a
 * restart).
 */
@Configuration
public class JwtKeyConfig {

  private static final Logger log = LoggerFactory.getLogger(JwtKeyConfig.class);
  private static final String HMAC_ALGORITHM = "HmacSHA256";

  @Bean
  public SecretKey jwtSecretKey(@Value("${app.jwt.secret:}") String configuredSecret) {
    byte[] keyBytes;
    if (configuredSecret == null || configuredSecret.isBlank()) {
      keyBytes = new byte[64];
      new SecureRandom().nextBytes(keyBytes);
      log.warn("APP_JWT_SECRET not set: generated a random JWT signing key for this run. "
          + "Tokens will not survive a restart.");
    } else {
      keyBytes = configuredSecret.getBytes(StandardCharsets.UTF_8);
      if (keyBytes.length < 32) {
        throw new IllegalStateException("APP_JWT_SECRET must be at least 32 bytes for HS256");
      }
    }
    return new SecretKeySpec(keyBytes, HMAC_ALGORITHM);
  }

  @Bean
  public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
  }

  @Bean
  public JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
    return NimbusJwtDecoder.withSecretKey(jwtSecretKey)
        .macAlgorithm(MacAlgorithm.HS256)
        .build();
  }
}

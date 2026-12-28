package com.hackerrank.challenge.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Login user, separate from the business domain (not a seller nor a buyer).
 * Role SELLER requires seller_id; role OPS requires it to be null (enforced by
 * a schema CHECK constraint).
 */
@Entity
@Table(name = "app_users")
@Getter
@NoArgsConstructor
public class AppUser {

  @Id
  private UUID id;

  @Column(nullable = false, unique = true, length = 254)
  private String email;

  @Column(name = "password_hash", nullable = false, length = 72)
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private AppUserRole role;

  @Column(name = "seller_id")
  private UUID sellerId;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  public AppUser(UUID id, String email, String passwordHash, AppUserRole role, UUID sellerId) {
    this.id = id;
    this.email = email;
    this.passwordHash = passwordHash;
    this.role = role;
    this.sellerId = sellerId;
    this.createdAt = OffsetDateTime.now();
  }
}

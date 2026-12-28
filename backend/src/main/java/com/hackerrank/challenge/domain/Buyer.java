package com.hackerrank.challenge.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "buyers")
@Getter
@NoArgsConstructor
public class Buyer {

  @Id
  private UUID id;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "seller_id", referencedColumnName = "id", insertable = false, updatable = false)
  private Seller seller;

  @Column(name = "full_name", nullable = false, length = 160)
  private String fullName;

  @Column(length = 254)
  private String email;

  @Column(length = 40)
  private String phone;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  public Buyer(UUID id, UUID sellerId, String fullName, String email, String phone) {
    this.id = id;
    this.sellerId = sellerId;
    this.fullName = fullName;
    this.email = email;
    this.phone = phone;
    this.createdAt = OffsetDateTime.now();
  }
}

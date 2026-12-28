package com.hackerrank.challenge.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "sellers")
@Getter
@NoArgsConstructor
public class Seller {

  @Id
  private UUID id;

  @Column(nullable = false, length = 120)
  private String name;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  public Seller(UUID id, String name) {
    this.id = id;
    this.name = name;
    this.createdAt = OffsetDateTime.now();
  }
}

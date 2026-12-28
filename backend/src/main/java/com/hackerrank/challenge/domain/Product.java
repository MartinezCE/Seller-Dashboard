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

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "products")
@Getter
@NoArgsConstructor
public class Product {

  @Id
  private UUID id;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "seller_id", referencedColumnName = "id", insertable = false, updatable = false)
  private Seller seller;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(name = "price_ars", nullable = false, precision = 14, scale = 2)
  private BigDecimal priceArs;

  @Column(nullable = false)
  private int stock;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  public Product(UUID id, UUID sellerId, String title, BigDecimal priceArs, int stock) {
    this.id = id;
    this.sellerId = sellerId;
    this.title = title;
    this.priceArs = priceArs;
    this.stock = stock;
    this.active = true;
    this.createdAt = OffsetDateTime.now();
  }
}

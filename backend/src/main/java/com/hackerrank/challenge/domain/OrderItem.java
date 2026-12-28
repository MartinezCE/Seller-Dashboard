package com.hackerrank.challenge.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_items")
@Getter
@NoArgsConstructor
public class OrderItem {

  @Id
  private UUID id;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumns({
      @JoinColumn(name = "order_id", referencedColumnName = "id", insertable = false, updatable = false),
      @JoinColumn(name = "seller_id", referencedColumnName = "seller_id", insertable = false, updatable = false)
  })
  @Setter
  private Order order;

  @Column(name = "product_id", nullable = false)
  private UUID productId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumns({
      @JoinColumn(name = "product_id", referencedColumnName = "id", insertable = false, updatable = false),
      @JoinColumn(name = "seller_id", referencedColumnName = "seller_id", insertable = false, updatable = false)
  })
  private Product product;

  @Column(nullable = false)
  private int quantity;

  @Column(name = "unit_price_ars", nullable = false, precision = 14, scale = 2)
  private BigDecimal unitPriceArs;

  public OrderItem(UUID id, UUID sellerId, UUID orderId, UUID productId, int quantity, BigDecimal unitPriceArs) {
    this.id = id;
    this.sellerId = sellerId;
    this.orderId = orderId;
    this.productId = productId;
    this.quantity = quantity;
    this.unitPriceArs = unitPriceArs;
  }
}

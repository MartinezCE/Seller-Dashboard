package com.hackerrank.challenge.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor
public class Order {

  public static final String CURRENCY_ARS = "ARS";

  @Id
  private UUID id;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @Column(name = "buyer_id", nullable = false)
  private UUID buyerId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumns({
      @JoinColumn(name = "buyer_id", referencedColumnName = "id", insertable = false, updatable = false),
      @JoinColumn(name = "seller_id", referencedColumnName = "seller_id", insertable = false, updatable = false)
  })
  private Buyer buyer;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private OrderStatus status;

  @Column(nullable = false, length = 3)
  private String currency;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Version
  private long version;

  @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<OrderItem> items = new ArrayList<>();

  public Order(UUID id, UUID sellerId, UUID buyerId, OrderStatus status, OffsetDateTime createdAt) {
    this.id = id;
    this.sellerId = sellerId;
    this.buyerId = buyerId;
    this.status = status;
    this.currency = CURRENCY_ARS;
    this.createdAt = createdAt;
  }

  public void addItem(OrderItem item) {
    items.add(item);
    item.setOrder(this);
  }

  /**
   * Order lifecycle: CREATED -> PAID -> PREPARING -> SHIPPED -> DELIVERED;
   * CANCELLED only before SHIPPED; RETURNED only after DELIVERED. Throws
   * IllegalStateException on an invalid transition.
   */
  public void transitionTo(OrderStatus newStatus) {
    if (newStatus == null) {
      throw new IllegalStateException("Status is required");
    }
    if (this.status == newStatus) {
      return;
    }
    boolean allowed = switch (this.status) {
      case CREATED -> newStatus == OrderStatus.PAID || newStatus == OrderStatus.CANCELLED;
      case PAID -> newStatus == OrderStatus.PREPARING || newStatus == OrderStatus.CANCELLED;
      case PREPARING -> newStatus == OrderStatus.SHIPPED || newStatus == OrderStatus.CANCELLED;
      case SHIPPED -> newStatus == OrderStatus.DELIVERED;
      case DELIVERED -> newStatus == OrderStatus.RETURNED;
      case CANCELLED, RETURNED -> false;
    };
    if (!allowed) {
      throw new IllegalStateException(
          "Cannot transition from " + this.status + " to " + newStatus);
    }
    this.status = newStatus;
  }
}

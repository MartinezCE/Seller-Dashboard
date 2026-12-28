package com.hackerrank.challenge.repository;

import com.hackerrank.challenge.domain.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {

  Optional<OrderItem> findByIdAndOrderId(UUID id, UUID orderId);
}

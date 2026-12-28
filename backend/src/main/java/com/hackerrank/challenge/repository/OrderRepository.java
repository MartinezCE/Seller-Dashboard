package com.hackerrank.challenge.repository;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

  Optional<Order> findByIdAndSellerId(UUID id, UUID sellerId);

  /**
   * Pessimistic write lock on the order row. Used when a buyer creates a
   * question: concurrent creations on the same order are serialized so the
   * duplicate check and the max-open-questions cap can never be bypassed by a
   * race.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT o FROM Order o WHERE o.id = :id")
  Optional<Order> findByIdForUpdate(@Param("id") UUID id);

  /**
   * {@code :buyerSearch} is a pre-escaped LIKE pattern (see
   * OrderService#escapeLikePattern): literal {@code %} and {@code _} in the
   * seller's input are escaped with {@code \} before this query runs, so a
   * buyer named e.g. "50% Off" can't be used to widen the match. Matching is
   * case-insensitive and always scoped to :sellerId first. The same term is
   * also matched as a prefix of the order id (the short order code shown in
   * the table), so a seller can paste/type that code to find an order.
   */
  @Query("""
      SELECT o FROM Order o
      JOIN o.buyer b
      WHERE o.sellerId = :sellerId
        AND o.createdAt >= :from
        AND o.createdAt <= :to
        AND (:status IS NULL OR o.status = :status)
        AND (:buyerSearch IS NULL
             OR LOWER(b.fullName) LIKE LOWER(CONCAT('%', :buyerSearch, '%')) ESCAPE '\\'
             OR LOWER(b.email) LIKE LOWER(CONCAT('%', :buyerSearch, '%')) ESCAPE '\\'
             OR LOWER(str(o.id)) LIKE LOWER(CONCAT(:buyerSearch, '%')) ESCAPE '\\')
        AND (:cursorCreatedAt IS NULL
             OR o.createdAt < :cursorCreatedAt
             OR (o.createdAt = :cursorCreatedAt AND o.id < :cursorId))
      ORDER BY o.createdAt DESC, o.id DESC
      """)
  List<Order> findPageBySeller(
      @Param("sellerId") UUID sellerId,
      @Param("status") OrderStatus status,
      @Param("buyerSearch") String buyerSearch,
      @Param("from") OffsetDateTime from,
      @Param("to") OffsetDateTime to,
      @Param("cursorCreatedAt") OffsetDateTime cursorCreatedAt,
      @Param("cursorId") UUID cursorId,
      Pageable pageable);

  /**
   * Total number of orders matching the same filters as
   * {@link #findPageBySeller} (status/buyer/date range), but ignoring the
   * cursor, so the frontend can render "Página X de Y" / "Mostrando N–M de
   * total" without changing the cursor contract itself.
   */
  @Query("""
      SELECT COUNT(o) FROM Order o
      JOIN o.buyer b
      WHERE o.sellerId = :sellerId
        AND o.createdAt >= :from
        AND o.createdAt <= :to
        AND (:status IS NULL OR o.status = :status)
        AND (:buyerSearch IS NULL
             OR LOWER(b.fullName) LIKE LOWER(CONCAT('%', :buyerSearch, '%')) ESCAPE '\\'
             OR LOWER(b.email) LIKE LOWER(CONCAT('%', :buyerSearch, '%')) ESCAPE '\\'
             OR LOWER(str(o.id)) LIKE LOWER(CONCAT(:buyerSearch, '%')) ESCAPE '\\')
      """)
  long countBySeller(
      @Param("sellerId") UUID sellerId,
      @Param("status") OrderStatus status,
      @Param("buyerSearch") String buyerSearch,
      @Param("from") OffsetDateTime from,
      @Param("to") OffsetDateTime to);

  /**
   * Revenue per billing order for the metrics dashboard: one row per order in
   * PAID/PREPARING/SHIPPED/DELIVERED (by creation date) with its total summed
   * in the database. The service folds the rows into the 7-day weekly buckets.
   */
  @Query("""
      SELECT o.createdAt AS createdAt,
             COALESCE(SUM(i.unitPriceArs * i.quantity), 0) AS total
      FROM Order o JOIN o.items i
      WHERE o.sellerId = :sellerId
        AND o.createdAt >= :from
        AND o.createdAt < :to
        AND o.status IN :statuses
      GROUP BY o.id, o.createdAt
      """)
  List<OrderRevenueRow> sumRevenuePerOrder(
      @Param("sellerId") UUID sellerId,
      @Param("from") OffsetDateTime from,
      @Param("to") OffsetDateTime to,
      @Param("statuses") List<OrderStatus> statuses);

  /** Projection of one order revenue row (order creation date + total). */
  interface OrderRevenueRow {
    OffsetDateTime getCreatedAt();

    BigDecimal getTotal();
  }

  /** Loads orders by id together with their items (for the urgency score). */
  @Query("""
      SELECT o FROM Order o
      LEFT JOIN FETCH o.items
      WHERE o.id IN :ids
      """)
  List<Order> findAllByIdWithItems(@Param("ids") List<UUID> ids);
}

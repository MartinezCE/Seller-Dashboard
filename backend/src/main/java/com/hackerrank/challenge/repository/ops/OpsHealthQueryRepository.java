package com.hackerrank.challenge.repository.ops;

import com.hackerrank.challenge.domain.OrderStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Read-only aggregation queries for the Ops sellers health view. Counts and
 * sums run in the database (a single grouped query per business table,
 * filtered by the 30-day window and by the seller); the "urgent" flag is not
 * computed here because it needs the on-the-fly score — the service resolves
 * it in code reusing the scoring service.
 */
@Repository
public class OpsHealthQueryRepository {

  private final EntityManager entityManager;

  public OpsHealthQueryRepository(EntityManager entityManager) {
    this.entityManager = entityManager;
  }

  /** Per-seller billing summary: order count and revenue of billing statuses. */
  public List<OrderBillingRow> orderBillingSummary(OffsetDateTime from, List<OrderStatus> billingStatuses) {
    Query query = entityManager.createQuery("""
        SELECT o.sellerId, COUNT(o), COALESCE(SUM(i.unitPriceArs * i.quantity), 0)
        FROM Order o JOIN o.items i
        WHERE o.createdAt >= :from AND o.status IN :statuses
        GROUP BY o.sellerId
        """);
    query.setParameter("from", from);
    query.setParameter("statuses", billingStatuses);
    @SuppressWarnings("unchecked")
    List<Object[]> rows = query.getResultList();
    return rows.stream()
        .map(row -> new OrderBillingRow((UUID) row[0], (long) row[1], (BigDecimal) row[2]))
        .toList();
  }

  /**
   * Per-seller revenue of billing orders created in a date range (one row per
   * order, with its creation timestamp so the service can fold it into the
   * current/previous 7-day block). Reuses the same billing statuses as the
   * 30-day summary; the range here is the 14-day window needed to compare
   * "current week vs previous week", same criterion as the Métricas revenue
   * variation.
   */
  public List<OrderRevenueWithDateRow> orderRevenueInRange(OffsetDateTime from, OffsetDateTime to,
      List<OrderStatus> billingStatuses) {
    Query query = entityManager.createQuery("""
        SELECT o.sellerId, o.createdAt, COALESCE(SUM(i.unitPriceArs * i.quantity), 0)
        FROM Order o JOIN o.items i
        WHERE o.createdAt >= :from AND o.createdAt < :to AND o.status IN :statuses
        GROUP BY o.sellerId, o.id, o.createdAt
        """);
    query.setParameter("from", from);
    query.setParameter("to", to);
    query.setParameter("statuses", billingStatuses);
    @SuppressWarnings("unchecked")
    List<Object[]> rows = query.getResultList();
    return rows.stream()
        .map(row -> new OrderRevenueWithDateRow((UUID) row[0], (OffsetDateTime) row[1], (BigDecimal) row[2]))
        .toList();
  }

  /**
   * Per-seller question summary: open count, oldest open date, answered count.
   */
  public List<QuestionHealthRow> questionHealthSummary(OffsetDateTime from) {
    Query query = entityManager.createQuery(
        """
            SELECT q.sellerId,
                   SUM(CASE WHEN q.status = com.hackerrank.challenge.domain.QuestionStatus.OPEN THEN 1 ELSE 0 END),
                   MIN(CASE WHEN q.status = com.hackerrank.challenge.domain.QuestionStatus.OPEN THEN q.createdAt ELSE NULL END),
                   SUM(CASE WHEN q.answeredAt IS NOT NULL THEN 1 ELSE 0 END)
            FROM Question q
            WHERE q.createdAt >= :from
            GROUP BY q.sellerId
            """);
    query.setParameter("from", from);
    @SuppressWarnings("unchecked")
    List<Object[]> rows = query.getResultList();
    return rows.stream()
        .map(row -> new QuestionHealthRow(
            (UUID) row[0],
            (long) row[1],
            (OffsetDateTime) row[2],
            (long) row[3]))
        .toList();
  }

  /** Per-seller count of failed notifications still under the retry cap. */
  public List<NotificationFailureRow> failedNotificationSummary(int maxAttempts) {
    Query query = entityManager.createQuery("""
        SELECT n.sellerId, COUNT(n)
        FROM Notification n
        WHERE n.status = com.hackerrank.challenge.domain.NotificationStatus.FAILED
          AND n.attempts < :maxAttempts
        GROUP BY n.sellerId
        """);
    query.setParameter("maxAttempts", maxAttempts);
    @SuppressWarnings("unchecked")
    List<Object[]> rows = query.getResultList();
    return rows.stream()
        .map(row -> new NotificationFailureRow((UUID) row[0], (long) row[1]))
        .toList();
  }

  /** Aggregated billing totals of one seller (order count + revenue). */
  public record OrderBillingRow(UUID sellerId, long orderCount, BigDecimal revenueArs) {
  }

  /** One billing order's revenue total with its creation timestamp. */
  public record OrderRevenueWithDateRow(UUID sellerId, OffsetDateTime createdAt, BigDecimal revenueArs) {
  }

  /**
   * Aggregated question totals of one seller (open count, oldest open, answered
   * count).
   */
  public record QuestionHealthRow(UUID sellerId, long openCount, OffsetDateTime oldestOpenAt,
      long answeredCount) {
  }

  /** Aggregated failed-notification count of one seller. */
  public record NotificationFailureRow(UUID sellerId, long failedCount) {
  }
}

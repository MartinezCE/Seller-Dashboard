package com.hackerrank.challenge.repository;

import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionRepository extends JpaRepository<Question, UUID> {

        Optional<Question> findByIdAndSellerId(UUID id, UUID sellerId);

        /**
         * Loads a question together with its order and the order items (the score
         * computation needs the order total and status). The order buyer/items are
         * fetched eagerly to avoid lazy-loading outside the persistence context.
         */
        @Query("""
                        SELECT q FROM Question q
                        LEFT JOIN FETCH q.order o
                        LEFT JOIN FETCH o.items
                        WHERE q.id = :id
                        """)
        Optional<Question> findByIdWithOrder(@Param("id") UUID id);

        List<Question> findByOrderIdAndSellerIdOrderByCreatedAtAsc(UUID orderId, UUID sellerId);

        List<Question> findBySellerIdAndStatusAndCreatedAtAfter(UUID sellerId, QuestionStatus status,
                        OffsetDateTime createdAfter);

        /**
         * Every question of the seller within the window, regardless of status
         * (OPEN and RESOLVED). Used by the seller queue when {@code unresolved=false}
         * asks for the full history instead of just the open backlog.
         */
        List<Question> findBySellerIdAndCreatedAtAfter(UUID sellerId, OffsetDateTime createdAfter);

        List<Question> findByStatusAndCreatedAtAfter(QuestionStatus status, OffsetDateTime createdAfter);

        long countByOrderIdAndStatus(UUID orderId, QuestionStatus status);

        /**
         * Order ids (within {@code orderIds}) that have at least one OPEN question,
         * scoped to the seller. Used by the order list to flag
         * {@code hasOpenQuestions} per row with a single extra query (IN clause)
         * instead of one query per order (no N+1).
         */
        @Query("""
                        SELECT DISTINCT q.orderId FROM Question q
                        WHERE q.sellerId = :sellerId
                          AND q.orderId IN :orderIds
                          AND q.status = com.hackerrank.challenge.domain.QuestionStatus.OPEN
                        """)
        List<UUID> findOrderIdsWithOpenQuestions(@Param("sellerId") UUID sellerId,
                        @Param("orderIds") List<UUID> orderIds);

        /**
         * Duplicate check on the normalized text (trimmed, case-folded) restricted
         * to OPEN questions of the order. Mirrors the normalization done in
         * QuestionTextValidator; keep both in sync.
         */
        @Query("""
                        SELECT COUNT(q) > 0 FROM Question q
                        WHERE q.orderId = :orderId
                          AND q.status = com.hackerrank.challenge.domain.QuestionStatus.OPEN
                          AND LOWER(TRIM(q.questionText)) = LOWER(TRIM(:text))
                        """)
        boolean existsOpenWithNormalizedText(@Param("orderId") UUID orderId, @Param("text") String text);

        /**
         * Oldest creation date among the seller's unresolved questions within the
         * metrics window (aggregated in the database).
         */
        @Query("""
                        SELECT MIN(q.createdAt) FROM Question q
                        WHERE q.sellerId = :sellerId
                          AND q.status = com.hackerrank.challenge.domain.QuestionStatus.OPEN
                          AND q.createdAt >= :createdAfter
                        """)
        OffsetDateTime findOldestOpenCreatedAt(@Param("sellerId") UUID sellerId,
                        @Param("createdAfter") OffsetDateTime createdAfter);

        /**
         * Average response time in seconds of the seller's questions answered within
         * the metrics window, computed in the database (epoch-second difference).
         * Null when there are no answered questions in the window.
         */
        @Query(value = """
                        SELECT AVG(EXTRACT(EPOCH FROM (answered_at - created_at)))
                        FROM questions
                        WHERE seller_id = :sellerId
                          AND answered_at IS NOT NULL
                          AND created_at >= :createdAfter
                        """, nativeQuery = true)
        Double avgResponseTimeSeconds(@Param("sellerId") UUID sellerId,
                        @Param("createdAfter") OffsetDateTime createdAfter);
}

package com.hackerrank.challenge.service;

import com.hackerrank.challenge.domain.Notification;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.dto.PriorityLevel;
import com.hackerrank.challenge.dto.SellerHealthResponse;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import com.hackerrank.challenge.repository.ops.OpsHealthQueryRepository;
import com.hackerrank.challenge.service.scoring.QuestionPriorityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ops sellers health view (read-only): one row per seller with an operational
 * summary over the last 30 days. Always live (never cached): the unresolved
 * backlog must reflect changes immediately. Counts and sums are aggregated in
 * the database; the "urgent" flag needs the on-the-fly score, so it is
 * computed in code reusing the scoring service. No buyer contact data is ever
 * exposed (only names already included in the question queue DTOs).
 */
@Service
public class OpsHealthService {

    static final int WINDOW_DAYS = 30;
    /**
     * Length of the current/previous block compared for the revenue variation
     * column (same criterion as Métricas).
     */
    static final int VARIATION_BLOCK_DAYS = 7;
    static final Set<OrderStatus> BILLING_STATUSES = EnumSet.of(
            OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    private final SellerRepository sellerRepository;
    private final QuestionRepository questionRepository;
    private final OrderRepository orderRepository;
    private final OpsHealthQueryRepository healthQueryRepository;
    private final QuestionPriorityService priorityService;

    public OpsHealthService(SellerRepository sellerRepository, QuestionRepository questionRepository,
            OrderRepository orderRepository, OpsHealthQueryRepository healthQueryRepository,
            QuestionPriorityService priorityService) {
        this.sellerRepository = sellerRepository;
        this.questionRepository = questionRepository;
        this.orderRepository = orderRepository;
        this.healthQueryRepository = healthQueryRepository;
        this.priorityService = priorityService;
    }

    @Transactional(readOnly = true)
    public List<SellerHealthResponse> sellersHealth() {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime windowStart = now.minusDays(WINDOW_DAYS);

        Map<UUID, OpsHealthQueryRepository.OrderBillingRow> billingBySeller = healthQueryRepository
                .orderBillingSummary(windowStart, List.copyOf(BILLING_STATUSES)).stream()
                .collect(Collectors.toMap(OpsHealthQueryRepository.OrderBillingRow::sellerId, row -> row));
        Map<UUID, OpsHealthQueryRepository.QuestionHealthRow> questionsBySeller = healthQueryRepository
                .questionHealthSummary(windowStart).stream()
                .collect(Collectors.toMap(OpsHealthQueryRepository.QuestionHealthRow::sellerId, row -> row));
        Map<UUID, Long> failedNotificationsBySeller = healthQueryRepository
                .failedNotificationSummary(Notification.MAX_ATTEMPTS).stream()
                .collect(Collectors.toMap(OpsHealthQueryRepository.NotificationFailureRow::sellerId,
                        OpsHealthQueryRepository.NotificationFailureRow::failedCount));
        Map<UUID, BigDecimal> revenueVariationBySeller = revenueVariationBySeller(now);

        // Urgency needs the on-the-fly score (waiting time moves with the clock):
        // load every open question of the window with its order items and score in
        // code, grouped by seller.
        List<Question> openQuestions = questionRepository.findByStatusAndCreatedAtAfter(
                QuestionStatus.OPEN, windowStart);
        Map<UUID, Order> ordersById = orderRepository.findAllByIdWithItems(
                openQuestions.stream().map(Question::getOrderId).distinct().toList()).stream()
                .collect(Collectors.toMap(Order::getId, order -> order));
        Map<UUID, Long> urgentBySeller = openQuestions.stream()
                .filter(q -> {
                    Order order = ordersById.get(q.getOrderId());
                    PriorityLevel level = priorityService.score(q, order, now).level();
                    return level == PriorityLevel.HIGH || level == PriorityLevel.CRITICAL;
                })
                .collect(Collectors.groupingBy(Question::getSellerId, Collectors.counting()));

        return sellerRepository.findAll().stream()
                .map(seller -> toRow(seller, billingBySeller, questionsBySeller,
                        failedNotificationsBySeller, urgentBySeller, revenueVariationBySeller, now))
                .toList();
    }

    /**
     * Revenue variation per seller: current 7-day block vs the previous 7-day
     * block (same formula as {@code MetricsService#revenueMetrics}, independent
     * of the 30-day window used by the rest of this view). Null when the
     * previous block billed 0. Loads both blocks (14 days) in a single grouped
     * query and folds each order into its block in code.
     */
    private Map<UUID, BigDecimal> revenueVariationBySeller(OffsetDateTime now) {
        OffsetDateTime currentBlockStart = now.minusDays(VARIATION_BLOCK_DAYS);
        OffsetDateTime previousBlockStart = now.minusDays(VARIATION_BLOCK_DAYS * 2L);

        Map<UUID, BigDecimal> currentBlockRevenue = new HashMap<>();
        Map<UUID, BigDecimal> previousBlockRevenue = new HashMap<>();
        for (OpsHealthQueryRepository.OrderRevenueWithDateRow row : healthQueryRepository
                .orderRevenueInRange(previousBlockStart, now, List.copyOf(BILLING_STATUSES))) {
            Map<UUID, BigDecimal> bucket = row.createdAt().isBefore(currentBlockStart)
                    ? previousBlockRevenue
                    : currentBlockRevenue;
            bucket.merge(row.sellerId(), row.revenueArs(), BigDecimal::add);
        }

        Map<UUID, BigDecimal> variationBySeller = new HashMap<>();
        for (Map.Entry<UUID, BigDecimal> entry : currentBlockRevenue.entrySet()) {
            UUID sellerId = entry.getKey();
            BigDecimal current = entry.getValue();
            BigDecimal previous = previousBlockRevenue.getOrDefault(sellerId, BigDecimal.ZERO);
            if (previous.compareTo(BigDecimal.ZERO) > 0) {
                variationBySeller.put(sellerId, current.subtract(previous)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(previous, 2, RoundingMode.HALF_UP));
            }
        }
        return variationBySeller;
    }

    private SellerHealthResponse toRow(Seller seller,
            Map<UUID, OpsHealthQueryRepository.OrderBillingRow> billingBySeller,
            Map<UUID, OpsHealthQueryRepository.QuestionHealthRow> questionsBySeller,
            Map<UUID, Long> failedNotificationsBySeller,
            Map<UUID, Long> urgentBySeller,
            Map<UUID, BigDecimal> revenueVariationBySeller,
            OffsetDateTime now) {
        UUID sellerId = seller.getId();
        OpsHealthQueryRepository.OrderBillingRow billing = billingBySeller.get(sellerId);
        OpsHealthQueryRepository.QuestionHealthRow questions = questionsBySeller.get(sellerId);

        long orderCount = billing != null ? billing.orderCount() : 0;
        BigDecimal revenue = billing != null ? billing.revenueArs() : BigDecimal.ZERO;
        long openCount = questions != null ? questions.openCount() : 0;
        OffsetDateTime oldestOpenAt = questions != null ? questions.oldestOpenAt() : null;
        Long oldestAgeHours = oldestOpenAt != null ? Duration.between(oldestOpenAt, now).toHours() : null;
        long failedNotifications = failedNotificationsBySeller.getOrDefault(sellerId, 0L);
        long urgentCount = urgentBySeller.getOrDefault(sellerId, 0L);
        BigDecimal revenueVariation = revenueVariationBySeller.get(sellerId);

        return new SellerHealthResponse(
                sellerId,
                seller.getName(),
                orderCount,
                openCount,
                urgentCount,
                oldestAgeHours,
                revenue,
                failedNotifications,
                revenueVariation,
                now);
    }
}

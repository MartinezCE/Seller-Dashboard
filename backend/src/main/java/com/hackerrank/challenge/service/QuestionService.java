package com.hackerrank.challenge.service;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.QuestionStatus;
import com.hackerrank.challenge.dto.CreateQuestionRequest;
import com.hackerrank.challenge.dto.CreateQuestionResponse;
import com.hackerrank.challenge.dto.PriorityLevel;
import com.hackerrank.challenge.dto.QuestionPageResponse;
import com.hackerrank.challenge.dto.QuestionResponse;
import com.hackerrank.challenge.repository.OrderItemRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.service.notification.NotificationService;
import com.hackerrank.challenge.service.notification.QuestionEscalatedEvent;
import com.hackerrank.challenge.service.scoring.QuestionPriorityService;
import com.hackerrank.challenge.service.scoring.QuestionScore;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Question lifecycle and queues.
 *
 * Buyer creation is serialized per order with a pessimistic lock on the order
 * row (SELECT ... FOR UPDATE): the duplicate check (409) and the max-open
 * questions cap (429) are evaluated under that lock, in that order, so
 * concurrent creations can never bypass the limits. The public response never
 * includes order data.
 *
 * Seller/Ops reads are always scoped to the last 30 days; a question outside
 * that window answers 404. Score/level/breakdown are computed on the fly.
 */
@Service
public class QuestionService {

  static final int MAX_OPEN_PER_ORDER = 5;
  static final int WINDOW_DAYS = 30;
  static final int DEFAULT_PAGE_SIZE = 50;
  static final int MAX_PAGE_SIZE = 100;

  private final QuestionRepository questionRepository;
  private final OrderRepository orderRepository;
  private final OrderItemRepository orderItemRepository;
  private final SellerRepository sellerRepository;
  private final QuestionTextValidator textValidator;
  private final QuestionPriorityService priorityService;
  private final ApplicationEventPublisher eventPublisher;

  public QuestionService(QuestionRepository questionRepository, OrderRepository orderRepository,
      OrderItemRepository orderItemRepository, SellerRepository sellerRepository,
      QuestionTextValidator textValidator,
      QuestionPriorityService priorityService, ApplicationEventPublisher eventPublisher) {
    this.questionRepository = questionRepository;
    this.orderRepository = orderRepository;
    this.orderItemRepository = orderItemRepository;
    this.sellerRepository = sellerRepository;
    this.textValidator = textValidator;
    this.priorityService = priorityService;
    this.eventPublisher = eventPublisher;
  }

  /**
   * Public buyer flow. Lock the order row first; then check duplicate (409)
   * and the open-questions cap (429), in that order, under the lock.
   */
  @Transactional
  public CreateQuestionResponse createQuestion(UUID orderId, CreateQuestionRequest request) {
    textValidator.validate(request.text());

    Order order = orderRepository.findByIdForUpdate(orderId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

    if (request.orderItemId() != null) {
      orderItemRepository.findByIdAndOrderId(request.orderItemId(), orderId)
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
              "The referenced item does not belong to this order"));
    }

    String normalized = textValidator.normalize(request.text());
    if (questionRepository.existsOpenWithNormalizedText(orderId, normalized)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "An identical question is already open for this order");
    }
    if (questionRepository.countByOrderIdAndStatus(orderId, QuestionStatus.OPEN) >= MAX_OPEN_PER_ORDER) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
          "This order already has " + MAX_OPEN_PER_ORDER + " open questions");
    }

    Question question = new Question(UUID.randomUUID(), order.getSellerId(), orderId,
        request.orderItemId(), request.text(), OffsetDateTime.now());
    questionRepository.save(question);

    // First score evaluation: publish an escalation event when the initial
    // score is HIGH/CRITICAL. The listener consumes it after this transaction
    // commits, so a notification is never sent for a rolled-back question.
    QuestionScore score = priorityService.score(question, order, OffsetDateTime.now());
    if (NotificationService.isEscalationLevel(score.level())) {
      eventPublisher.publishEvent(new QuestionEscalatedEvent(question.getId(), question.getSellerId()));
    }

    return new CreateQuestionResponse(question.getId(), question.getStatus(), question.getCreatedAt());
  }

  @Transactional(readOnly = true)
  public List<QuestionResponse> listOrderQuestions(UUID sellerId, UUID orderId) {
    orderRepository.findByIdAndSellerId(orderId, sellerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    OffsetDateTime now = OffsetDateTime.now();
    return questionRepository.findByOrderIdAndSellerIdOrderByCreatedAtAsc(orderId, sellerId).stream()
        .map(q -> toResponse(q, now))
        .toList();
  }

  @Transactional
  public QuestionResponse answer(UUID sellerId, UUID questionId, String answerText) {
    if (answerText == null || answerText.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Answer must not be empty");
    }
    if (answerText.length() > QuestionTextValidator.MAX_LENGTH) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Answer must be at most " + QuestionTextValidator.MAX_LENGTH + " characters");
    }
    Question question = findVisibleQuestion(sellerId, questionId);
    if (question.getStatus() != QuestionStatus.OPEN) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Question is already resolved");
    }
    question.resolveWithAnswer(answerText, OffsetDateTime.now());
    questionRepository.flush();
    return toResponse(question, OffsetDateTime.now());
  }

  @Transactional
  public QuestionResponse resolve(UUID sellerId, UUID questionId) {
    Question question = findVisibleQuestion(sellerId, questionId);
    if (question.getStatus() != QuestionStatus.OPEN) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Question is already resolved");
    }
    question.resolveManually(OffsetDateTime.now());
    questionRepository.flush();
    return toResponse(question, OffsetDateTime.now());
  }

  @Transactional(readOnly = true)
  public QuestionPageResponse listSellerQueue(UUID sellerId, boolean unresolvedOnly, boolean urgentOnly,
      int page, int size) {
    OffsetDateTime now = OffsetDateTime.now();
    List<Question> questions = unresolvedOnly
        ? questionRepository.findBySellerIdAndStatusAndCreatedAtAfter(
            sellerId, QuestionStatus.OPEN, now.minusDays(WINDOW_DAYS))
        : questionRepository.findBySellerIdAndCreatedAtAfter(
            sellerId, now.minusDays(WINDOW_DAYS));
    if (urgentOnly) {
      // Same HIGH/CRITICAL criterion used for the "urgent" card in metrics
      // (MetricsService#questionMetrics), applied before pagination.
      questions = questions.stream()
          .filter(q -> isUrgent(priorityService.score(q, now).level()))
          .toList();
    }
    return toPage(questions, now, page, size, Collections.emptyMap());
  }

  private boolean isUrgent(PriorityLevel level) {
    return level == PriorityLevel.HIGH || level == PriorityLevel.CRITICAL;
  }

  /**
   * Ops' global unresolved-questions queue: every seller, last 30 days,
   * ordered by importance score descending with ties broken by oldest first
   * (same {@code QuestionPriorityService#queueOrder} used by the seller's own
   * queue), applied before pagination so page boundaries stay consistent.
   * Includes each question's {@code sellerName} (irrelevant for the seller's
   * own single-seller queue, so only populated here).
   */
  @Transactional(readOnly = true)
  public QuestionPageResponse listOpsQueue(int page, int size) {
    OffsetDateTime now = OffsetDateTime.now();
    List<Question> questions = questionRepository.findByStatusAndCreatedAtAfter(
        QuestionStatus.OPEN, now.minusDays(WINDOW_DAYS));
    Map<UUID, String> sellerNamesById = sellerRepository.findAll().stream()
        .collect(Collectors.toMap(Seller::getId, Seller::getName));
    return toPage(questions, now, page, size, sellerNamesById);
  }

  /**
   * A question is visible only if it belongs to the seller (404 otherwise) and
   * was created within the last 30 days (404 when older).
   */
  private Question findVisibleQuestion(UUID sellerId, UUID questionId) {
    Question question = questionRepository.findByIdAndSellerId(questionId, sellerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
    if (question.getCreatedAt().isBefore(OffsetDateTime.now().minusDays(WINDOW_DAYS))) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found");
    }
    return question;
  }

  /**
   * Sorts by importance score descending (ties broken by oldest first, see
   * {@code QuestionPriorityService#queueOrder}) and only then slices the page,
   * so the ordering is always consistent with pagination regardless of which
   * queue (seller or Ops) is being paged.
   */
  private QuestionPageResponse toPage(List<Question> questions, OffsetDateTime now, int page, int size,
      Map<UUID, String> sellerNamesById) {
    int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    int pageNumber = Math.max(page, 0);
    Comparator<Question> order = priorityService.queueOrder(now);
    List<Question> sorted = questions.stream().sorted(order).toList();
    int fromIndex = Math.min(pageNumber * pageSize, sorted.size());
    int toIndex = Math.min(fromIndex + pageSize, sorted.size());
    List<QuestionResponse> content = sorted.subList(fromIndex, toIndex).stream()
        .map(q -> toResponse(q, now, sellerNamesById.get(q.getSellerId())))
        .toList();
    return new QuestionPageResponse(content, pageNumber, pageSize, sorted.size());
  }

  private QuestionResponse toResponse(Question question, OffsetDateTime now) {
    return toResponse(question, now, null);
  }

  private QuestionResponse toResponse(Question question, OffsetDateTime now, String sellerName) {
    QuestionScore score = priorityService.score(question, now);
    String buyerName = question.getOrder().getBuyer() != null
        ? question.getOrder().getBuyer().getFullName()
        : null;
    String itemTitle = null;
    if (question.getOrderItemId() != null && question.getOrderItem() != null
        && question.getOrderItem().getProduct() != null) {
      itemTitle = question.getOrderItem().getProduct().getTitle();
    }
    return new QuestionResponse(
        question.getId(),
        question.getOrderId(),
        question.getOrderItemId(),
        itemTitle,
        buyerName,
        sellerName,
        question.getQuestionText(),
        question.getAnswerText(),
        question.getStatus(),
        question.getCreatedAt(),
        question.getAnsweredAt(),
        score.score(),
        score.level(),
        score.breakdown());
  }
}

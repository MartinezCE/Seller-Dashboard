package com.hackerrank.challenge.config;

import com.hackerrank.challenge.domain.AppUser;
import com.hackerrank.challenge.domain.AppUserRole;
import com.hackerrank.challenge.domain.Buyer;
import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Product;
import com.hackerrank.challenge.domain.Question;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.repository.AppUserRepository;
import com.hackerrank.challenge.repository.BuyerRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.ProductRepository;
import com.hackerrank.challenge.repository.QuestionRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Small demo dataset, active by default. Dates are relative to "now" so the
 * demo
 * data never goes stale. The volume seeder (200k orders) is a separate class,
 * disabled by default.
 *
 * Sizing per seller (tuned so the frontend has real data to click through):
 * ~80 orders (55 inside the order list's default 30-day window, enough for 3+
 * pages of 20; 25 older, to exercise date filters), covering every
 * {@link OrderStatus} through valid lifecycle transitions, 10 buyers and
 * varied item counts/amounts; ~40 questions over the last 30 days (open and
 * resolved, spread across every priority band computed by
 * QuestionPriorityService, some tied to a specific order item), capped at 5
 * per order like the real create-question flow. All of it is deterministic
 * (index-based, no RNG) so re-reading the seed in tests or screenshots is
 * stable.
 */
@Component
@org.springframework.core.annotation.Order(1)
@RequiredArgsConstructor
public class DevDataSeeder implements CommandLineRunner {

  private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

  /** Orders inside the order list's default lookback (OrderService). */
  private static final int ORDERS_IN_WINDOW = 55;
  /** Orders older than the default window, to exercise explicit date filters. */
  private static final int ORDERS_OUT_OF_WINDOW = 25;
  private static final int ORDERS_PER_SELLER = ORDERS_IN_WINDOW + ORDERS_OUT_OF_WINDOW;
  private static final int DEFAULT_WINDOW_DAYS = 30;
  private static final int QUESTIONS_PER_SELLER = 40;
  private static final int QUESTIONS_WINDOW_DAYS = 30;
  /** Mirrors the buyer-facing limit enforced in BuyerQuestionController. */
  private static final int MAX_OPEN_QUESTIONS_PER_ORDER = 5;

  /**
   * Four extra sellers, each showcasing one of the Ops "Vendedores" revenue
   * variation cases (current 7-day block vs the previous 7-day block, same
   * formula as {@code OpsHealthService#revenueVariationBySeller}): up,
   * down, unchanged and "no previous data to compare". Kept separate from the
   * 3 main demo sellers above so neither this test data nor
   * {@link DevDataSeederTest}'s exact-count assertions on those 3 sellers are
   * affected. Current-block orders land on days 1-6 ago and previous-block
   * orders on days 8-13 ago (never on today or on the day-7/day-14
   * boundaries), so re-running the seed on a later day never shifts a row
   * into the wrong block.
   */
  private static final String VARIATION_UP_SELLER = "Librería Norte";
  private static final String VARIATION_DOWN_SELLER = "Deportes Sur";
  private static final String VARIATION_FLAT_SELLER = "Casa Verde";
  private static final String VARIATION_NO_PREVIOUS_SELLER = "Tienda Nueva";

  /**
   * Full lifecycle histories expressed as transition chains (each applied via
   * {@link Order#transitionTo}, so every intermediate hop is a valid domain
   * transition): CREATED -> PAID -> PREPARING -> SHIPPED -> DELIVERED, with
   * CANCELLED branching before SHIPPED and RETURNED only after DELIVERED.
   */
  private static final List<List<OrderStatus>> STATUS_HISTORIES = List.of(
      List.of(OrderStatus.CREATED),
      List.of(OrderStatus.CREATED, OrderStatus.PAID),
      List.of(OrderStatus.CREATED, OrderStatus.PAID, OrderStatus.PREPARING),
      List.of(OrderStatus.CREATED, OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.SHIPPED),
      List.of(OrderStatus.CREATED, OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.SHIPPED,
          OrderStatus.DELIVERED),
      List.of(OrderStatus.CREATED, OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.SHIPPED,
          OrderStatus.DELIVERED, OrderStatus.RETURNED),
      List.of(OrderStatus.CREATED, OrderStatus.CANCELLED),
      List.of(OrderStatus.CREATED, OrderStatus.PAID, OrderStatus.CANCELLED));

  private final SellerRepository sellerRepository;
  private final BuyerRepository buyerRepository;
  private final ProductRepository productRepository;
  private final QuestionRepository questionRepository;
  private final OrderRepository orderRepository;
  private final AppUserRepository appUserRepository;
  private final PasswordEncoder passwordEncoder;

  @Value("${app.demo-password:demo1234}")
  private String demoPassword;

  @Override
  @Transactional
  public void run(String... args) {
    if (sellerRepository.count() > 0) {
      log.info("Dev seed skipped: sellers already exist");
      return;
    }

    List<Seller> sellers = List.of(
        new Seller(UUID.randomUUID(), "TecnoShop"),
        new Seller(UUID.randomUUID(), "ModaSur"),
        new Seller(UUID.randomUUID(), "HogarFeliz"));
    sellerRepository.saveAll(sellers);

    seedUsers(sellers);

    OffsetDateTime now = OffsetDateTime.now();
    int totalOrders = 0;
    int totalQuestions = 0;

    for (Seller seller : sellers) {
      UUID sellerId = seller.getId();

      List<Buyer> buyers = List.of(
          new Buyer(UUID.randomUUID(), sellerId, "Martina López", "martina.lopez@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Julián Pereyra", "julian.pereyra@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Carla Domínguez", "carla.dominguez@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Diego Fernández", "diego.fernandez@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Lucía Gómez", "lucia.gomez@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Marcos Ruiz", "marcos.ruiz@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Valentina Acosta", "valentina.acosta@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Nicolás Herrera", "nicolas.herrera@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Sofía Molina", "sofia.molina@example.com", null),
          new Buyer(UUID.randomUUID(), sellerId, "Emiliano Castro", "emiliano.castro@example.com", null));
      buyerRepository.saveAll(buyers);

      List<Product> products = List.of(
          new Product(UUID.randomUUID(), sellerId, "Auriculares inalámbricos", new BigDecimal("45999.00"), 25),
          new Product(UUID.randomUUID(), sellerId, "Cargador USB-C 65W", new BigDecimal("32999.00"), 40),
          new Product(UUID.randomUUID(), sellerId, "Funda reforzada", new BigDecimal("12500.00"), 60),
          new Product(UUID.randomUUID(), sellerId, "Mouse inalámbrico", new BigDecimal("18999.00"), 35),
          new Product(UUID.randomUUID(), sellerId, "Teclado mecánico", new BigDecimal("78500.00"), 15),
          new Product(UUID.randomUUID(), sellerId, "Monitor 27\"", new BigDecimal("215000.00"), 8));
      productRepository.saveAll(products);

      List<Order> orders = seedOrders(sellerId, buyers, products, now);
      orderRepository.saveAll(orders);
      int questionCount = seedQuestions(sellerId, orders, now);

      totalOrders += orders.size();
      totalQuestions += questionCount;
    }

    int variationShowcaseOrders = seedRevenueVariationShowcase(now);
    totalOrders += variationShowcaseOrders;

    log.info("Dev seed done: {} sellers, {} orders, {} questions",
        sellers.size() + 4, totalOrders, totalQuestions);
  }

  /**
   * Seeds the 4 extra sellers described above: one per Ops "Vendedores"
   * revenue variation case. Each seller gets 1 buyer, 1 product and exactly
   * the orders needed for its case (at least 2 billing orders per 7-day
   * block, so the compared total is never a single order's amount); every
   * order's total equals the sum of its own items, by construction (one item
   * per order here, quantity 1, unit price = the target amount). No login
   * user is created for them: they only exist to be read via Ops' read-only
   * views.
   */
  private int seedRevenueVariationShowcase(OffsetDateTime now) {
    VariationShowcaseSeller up = seedVariationShowcaseSeller(VARIATION_UP_SELLER);
    VariationShowcaseSeller down = seedVariationShowcaseSeller(VARIATION_DOWN_SELLER);
    VariationShowcaseSeller flat = seedVariationShowcaseSeller(VARIATION_FLAT_SELLER);
    VariationShowcaseSeller noPrevious = seedVariationShowcaseSeller(VARIATION_NO_PREVIOUS_SELLER);

    List<Order> orders = new ArrayList<>();

    // "Sube": current block 900 + 600 = 1500 (+ a CANCELLED 5000 that must not
    // count), previous block 600 + 400 = 1000 -> +50.0%.
    orders.addAll(variationBlockOrders(up, new BigDecimal[] {
        new BigDecimal("900.00"), new BigDecimal("600.00") }, now, 1, 4));
    orders.add(cancelledShowcaseOrder(up, now.minusDays(2), new BigDecimal("5000.00")));
    orders.addAll(variationBlockOrders(up, new BigDecimal[] {
        new BigDecimal("600.00"), new BigDecimal("400.00") }, now, 8, 11));

    // "Baja": current block 500 + 300 = 800, previous block 600 + 400 = 1000 ->
    // -20.0%.
    orders.addAll(variationBlockOrders(down, new BigDecimal[] {
        new BigDecimal("500.00"), new BigDecimal("300.00") }, now, 1, 4));
    orders.addAll(variationBlockOrders(down, new BigDecimal[] {
        new BigDecimal("600.00"), new BigDecimal("400.00") }, now, 8, 11));

    // "Cero": current block 600 + 400 = 1000, previous block 500 + 500 = 1000 ->
    // 0.0%.
    orders.addAll(variationBlockOrders(flat, new BigDecimal[] {
        new BigDecimal("600.00"), new BigDecimal("400.00") }, now, 1, 4));
    orders.addAll(variationBlockOrders(flat, new BigDecimal[] {
        new BigDecimal("500.00"), new BigDecimal("500.00") }, now, 8, 11));

    // "Sin comparación": current block 600 + 400 = 1000, nothing at all in the
    // previous block -> null (never divides by zero).
    orders.addAll(variationBlockOrders(noPrevious, new BigDecimal[] {
        new BigDecimal("600.00"), new BigDecimal("400.00") }, now, 1, 4));

    orderRepository.saveAll(orders);
    return orders.size();
  }

  /** A seller plus the single buyer/product it needs for its showcase orders. */
  private record VariationShowcaseSeller(UUID sellerId, UUID buyerId, UUID productId) {
  }

  private VariationShowcaseSeller seedVariationShowcaseSeller(String sellerName) {
    Seller seller = new Seller(UUID.randomUUID(), sellerName);
    sellerRepository.save(seller);
    UUID sellerId = seller.getId();
    Buyer buyer = new Buyer(UUID.randomUUID(), sellerId, "Comprador Demo",
        "comprador.demo@example.com", null);
    buyerRepository.save(buyer);
    Product product = new Product(UUID.randomUUID(), sellerId, "Producto Demo",
        new BigDecimal("500.00"), 50);
    productRepository.save(product);
    return new VariationShowcaseSeller(sellerId, buyer.getId(), product.getId());
  }

  /**
   * Builds one {@link OrderStatus#DELIVERED} (billing) order per given
   * amount, spread across the given day range (never on the range's edges)
   * so every amount lands squarely inside its 7-day block.
   */
  private List<Order> variationBlockOrders(VariationShowcaseSeller seller, BigDecimal[] amounts,
      OffsetDateTime now, int firstDayAgo, int secondDayAgo) {
    List<Order> orders = new ArrayList<>();
    int[] daysAgo = { firstDayAgo, secondDayAgo };
    for (int i = 0; i < amounts.length; i++) {
      int dayAgo = daysAgo[i % daysAgo.length];
      OffsetDateTime createdAt = now.minusDays(dayAgo).minusHours(2);
      Order order = new Order(UUID.randomUUID(), seller.sellerId(), seller.buyerId(),
          OrderStatus.CREATED, createdAt);
      order.transitionTo(OrderStatus.PAID);
      order.transitionTo(OrderStatus.PREPARING);
      order.transitionTo(OrderStatus.SHIPPED);
      order.transitionTo(OrderStatus.DELIVERED);
      order.addItem(new OrderItem(UUID.randomUUID(), seller.sellerId(), order.getId(),
          seller.productId(), 1, amounts[i]));
      orders.add(order);
    }
    return orders;
  }

  /**
   * A CANCELLED order (never a billing status) used by the "Sube" seller to
   * prove the non-billing filter: its amount must never be counted into
   * either 7-day block.
   */
  private Order cancelledShowcaseOrder(VariationShowcaseSeller seller, OffsetDateTime createdAt,
      BigDecimal amountArs) {
    Order order = new Order(UUID.randomUUID(), seller.sellerId(), seller.buyerId(),
        OrderStatus.CREATED, createdAt);
    order.transitionTo(OrderStatus.CANCELLED);
    order.addItem(new OrderItem(UUID.randomUUID(), seller.sellerId(), order.getId(),
        seller.productId(), 1, amountArs));
    return order;
  }

  /**
   * Builds {@value #ORDERS_PER_SELLER} orders per seller: the first
   * {@value #ORDERS_IN_WINDOW} land inside the order list's default
   * {@value #DEFAULT_WINDOW_DAYS}-day window (spread hourly so pagination has
   * 3+ pages of 20), the remaining {@value #ORDERS_OUT_OF_WINDOW} land further
   * back (31-75 days) to exercise explicit date filters without polluting the
   * default view. Within the in-window slice, billing-eligible statuses are
   * weighted into the current 7-day block (days 0-6) more than the previous
   * one (days 7-13) so the revenue metrics show a clear week-over-week swing.
   * Statuses cycle through {@link #STATUS_HISTORIES} and are reached only via
   * valid {@link Order#transitionTo} hops; amounts and item counts vary by
   * index so orders are not uniform.
   */
  private List<Order> seedOrders(UUID sellerId, List<Buyer> buyers, List<Product> products,
      OffsetDateTime now) {
    List<Order> orders = new ArrayList<>(ORDERS_PER_SELLER);

    for (int i = 0; i < ORDERS_IN_WINDOW; i++) {
      // Days 0-5 (current week): one order every ~2.4h -> dense, mostly billing
      // statuses. Days 6-29: one every ~14.6h, lighter mix including non-billing
      // statuses, so the previous week clearly bills less than the current one.
      boolean currentWeek = i < 24;
      OffsetDateTime createdAt = currentWeek
          ? now.minusHours(i * 2L + 1)
          : now.minusDays(6).minusHours((i - 24) * 14L + 3);
      List<OrderStatus> history = currentWeek
          ? billingLeaningHistory(i)
          : STATUS_HISTORIES.get(i % STATUS_HISTORIES.size());
      orders.add(buildOrder(sellerId, buyers, products, i, createdAt, history));
    }
    for (int i = 0; i < ORDERS_OUT_OF_WINDOW; i++) {
      OffsetDateTime createdAt = now.minusDays(DEFAULT_WINDOW_DAYS + 1 + i * 2L);
      List<OrderStatus> history = STATUS_HISTORIES.get(i % STATUS_HISTORIES.size());
      orders.add(buildOrder(sellerId, buyers, products, ORDERS_IN_WINDOW + i, createdAt, history));
    }
    return orders;
  }

  /** 5 of every 6 current-week orders resolve to a billing status. */
  private List<OrderStatus> billingLeaningHistory(int index) {
    return (index % 6 == 0)
        ? STATUS_HISTORIES.get(index % STATUS_HISTORIES.size())
        : STATUS_HISTORIES.get(2 + (index % 4)); // PREPARING, SHIPPED, DELIVERED or DELIVERED+RETURNED chains
  }

  private Order buildOrder(UUID sellerId, List<Buyer> buyers, List<Product> products, int index,
      OffsetDateTime createdAt, List<OrderStatus> statusHistory) {
    Buyer buyer = buyers.get(index % buyers.size());
    Order order = new Order(UUID.randomUUID(), sellerId, buyer.getId(), statusHistory.get(0), createdAt);
    for (int s = 1; s < statusHistory.size(); s++) {
      order.transitionTo(statusHistory.get(s));
    }

    int itemCount = 1 + (index % 3); // 1-3 items
    for (int j = 0; j < itemCount; j++) {
      Product product = products.get((index + j) % products.size());
      int quantity = 1 + ((index + j) % 3); // 1-3 units, varies amounts further
      order.addItem(new OrderItem(
          UUID.randomUUID(), sellerId, order.getId(), product.getId(), quantity, product.getPriceArs()));
    }
    return order;
  }

  /**
   * {@value #QUESTIONS_PER_SELLER} questions per seller, all created within
   * the last {@value #QUESTIONS_WINDOW_DAYS} days (the metrics window), spread
   * across orders so no order exceeds {@value #MAX_OPEN_QUESTIONS_PER_ORDER}
   * open questions at once (same cap the public create-question endpoint
   * enforces). The age/keyword/order mix is chosen so the resulting 0-100
   * score (see QuestionPriorityService) lands in every priority band: fresh
   * plain questions (LOW), a few hours old or a mid-value order (MEDIUM), a
   * complaint keyword or an old question on a shipped order (HIGH), and old
   * complaints on high-value shipped/delivered orders (CRITICAL). Every third
   * question is answered (RESOLVED) with a varied response time; every fourth
   * references a specific order item.
   */
  private int seedQuestions(UUID sellerId, List<Order> orders, OffsetDateTime now) {
    List<Question> questions = new ArrayList<>();
    List<Order> candidateOrders = orders.stream()
        .filter(o -> !o.getItems().isEmpty())
        .toList();
    Map<UUID, Integer> openPerOrder = new HashMap<>();

    // Anchor question: guaranteed to score the maximum 100 (40 waiting + 30
    // complaint keyword + 20 high order value + 10 shipped/delivered status)
    // and to be older than any other seeded question, so it always ranks first
    // in the unresolved queue even as ties are broken by oldest-first.
    Order anchorOrder = candidateOrders.stream()
        .filter(o -> o.getStatus() == OrderStatus.SHIPPED || o.getStatus() == OrderStatus.DELIVERED)
        .max(java.util.Comparator.comparing(o -> orderTotal(o)))
        .orElse(candidateOrders.get(0));
    questions.add(new Question(UUID.randomUUID(), sellerId, anchorOrder.getId(), null,
        "Hola, el paquete no llegó y ya pasaron varios días. Quiero un reembolso.",
        now.minusDays(QUESTIONS_WINDOW_DAYS).plusMinutes(1)));
    openPerOrder.put(anchorOrder.getId(), 1);

    String[] prompts = {
        "¿Tienen tracking del envío?",
        "¿Puedo cambiar la dirección de entrega?",
        "¿Qué garantía tiene el producto?",
        "Hola, el paquete no llegó todavía, ¿pueden confirmar el estado?",
        "El producto vino roto, quiero un reembolso.",
        "Necesito cancelar el pedido, ¿todavía se puede?",
        "Quiero hacer un reclamo por la demora en la entrega.",
        "¿Cuánto tarda en llegar a mi domicilio?",
        "¿El color es igual al de la foto?",
        "¿Puedo retirar por el local en vez de recibir el envío?"
    };

    // Walk orders round-robin but track open-question counts per order (not just
    // the previous iteration) so no single order ever exceeds
    // MAX_OPEN_QUESTIONS_PER_ORDER open questions, matching the real endpoint's
    // cap even though the same order is revisited many iterations later. Loops
    // one fewer time than QUESTIONS_PER_SELLER because the anchor question
    // above already counts towards the per-seller total.
    for (int i = 0; i < QUESTIONS_PER_SELLER - 1 && !candidateOrders.isEmpty(); i++) {
      int orderIndex = i % candidateOrders.size();
      Order order = candidateOrders.get(orderIndex);

      boolean resolved = i % 3 == 0;
      boolean onSpecificItem = i % 4 == 0;
      OrderItem item = onSpecificItem ? order.getItems().get(i % order.getItems().size()) : null;
      String text = prompts[i % prompts.length];

      // Age spread across the 30-day window: recent (hours) through old (near the
      // window edge), cycling so every priority band is represented.
      long ageHours = switch (i % 6) {
        case 0 -> 2; // very fresh
        case 1 -> 20; // same day
        case 2 -> 3 * 24; // a few days
        case 3 -> 10 * 24; // over a week
        case 4 -> 20 * 24; // deep in the window
        default -> 29 * 24 + 20; // near the 30-day edge
      };
      OffsetDateTime createdAt = now.minusHours(ageHours);
      if (createdAt.isBefore(now.minusDays(QUESTIONS_WINDOW_DAYS))) {
        createdAt = now.minusDays(QUESTIONS_WINDOW_DAYS).plusHours(1);
      }

      if (!resolved) {
        int currentOpen = openPerOrder.getOrDefault(order.getId(), 0);
        if (currentOpen >= MAX_OPEN_QUESTIONS_PER_ORDER) {
          continue; // keep the per-order open cap; drop instead of overflowing
        }
        openPerOrder.put(order.getId(), currentOpen + 1);
        questions.add(new Question(UUID.randomUUID(), sellerId, order.getId(),
            item != null ? item.getId() : null, text, createdAt));
      } else {
        Question question = new Question(UUID.randomUUID(), sellerId, order.getId(),
            item != null ? item.getId() : null, text, createdAt);
        // Varied response times: 15 minutes up to ~2 days.
        long responseMinutes = 15L + (i % 8) * 180L;
        OffsetDateTime answeredAt = createdAt.plusMinutes(responseMinutes);
        if (answeredAt.isAfter(now)) {
          answeredAt = now;
        }
        question.resolveWithAnswer("Gracias por tu consulta, ya lo estamos resolviendo.", answeredAt);
        questions.add(question);
      }
    }
    questionRepository.saveAll(questions);
    return questions.size();
  }

  /**
   * Sum of item unit price * quantity for an order, used to pick the
   * highest-value order.
   */
  private BigDecimal orderTotal(Order order) {
    BigDecimal total = BigDecimal.ZERO;
    for (OrderItem item : order.getItems()) {
      total = total.add(item.getUnitPriceArs().multiply(BigDecimal.valueOf(item.getQuantity())));
    }
    return total;
  }

  /**
   * Demo login users: one SELLER per seeded seller (email derived from the
   * seller name) plus one OPS user. All share the same configurable demo
   * password (default demo1234).
   */
  private void seedUsers(List<Seller> sellers) {
    String passwordHash = passwordEncoder.encode(demoPassword);
    List<AppUser> users = new ArrayList<>();
    for (Seller seller : sellers) {
      String localPart = seller.getName().toLowerCase().replaceAll("[^a-z0-9]+", "");
      users.add(new AppUser(UUID.randomUUID(), localPart + "@demo.test", passwordHash,
          AppUserRole.SELLER, seller.getId()));
    }
    users.add(new AppUser(UUID.randomUUID(), "ops@demo.test", passwordHash, AppUserRole.OPS, null));
    appUserRepository.saveAll(users);
    log.info("Dev seed users: {} seller logins + 1 ops (password from APP_DEMO_PASSWORD, default demo1234)",
        sellers.size());
  }
}

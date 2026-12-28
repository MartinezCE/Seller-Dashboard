package com.hackerrank.challenge.config;

import com.hackerrank.challenge.domain.AppUser;
import com.hackerrank.challenge.domain.AppUserRole;
import com.hackerrank.challenge.domain.Buyer;
import com.hackerrank.challenge.domain.OrderStatus;
import com.hackerrank.challenge.domain.Product;
import com.hackerrank.challenge.domain.Seller;
import com.hackerrank.challenge.repository.AppUserRepository;
import com.hackerrank.challenge.repository.BuyerRepository;
import com.hackerrank.challenge.repository.ProductRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Volume seed (Hito 8): 200k orders spread over the last 2 years for a
 * dedicated volume seller, to validate pagination, indexes and metric queries
 * against a large dataset. Disabled by default; enable with
 * {@code SEED_VOLUME_ENABLED=true}.
 * <p>
 * Skips silently when the volume seller already exists (re-runs are
 * idempotent). Rows are inserted in JDBC batches of 5k orders (with their
 * items) inside small transactions: fast on H2 and without loading entities
 * into memory.
 * <p>
 * Also creates a SELLER login user for the volume seller (only while the seed
 * is enabled), so it can be used to measure endpoint performance against the
 * large dataset through the normal authenticated API. Shares the same demo
 * password as {@code DevDataSeeder} ({@code APP_DEMO_PASSWORD}).
 */
@Component
@Order(2)
@RequiredArgsConstructor
public class VolumeDataSeeder implements CommandLineRunner {

  private static final Logger log = LoggerFactory.getLogger(VolumeDataSeeder.class);

  /** Marker seller proving the volume seed already ran (idempotency). */
  private static final String VOLUME_SELLER_NAME = "VolumeSeller";
  private static final int VOLUME_ORDERS = 200_000;
  private static final int VOLUME_BUYERS_PER_SELLER = 200;
  private static final int VOLUME_PRODUCTS_PER_SELLER = 20;
  private static final int BATCH_SIZE = 5_000;
  private static final int SPREAD_DAYS = 730; // ~2 years
  private static final long SPREAD_HOURS = SPREAD_DAYS * 24L;

  /** Weighted distribution: most volume ends up in billing statuses. */
  private static final OrderStatus[] STATUS_POOL = {
      OrderStatus.DELIVERED, OrderStatus.DELIVERED, OrderStatus.DELIVERED, OrderStatus.DELIVERED,
      OrderStatus.SHIPPED, OrderStatus.SHIPPED,
      OrderStatus.PREPARING,
      OrderStatus.PAID,
      OrderStatus.CREATED,
      OrderStatus.CANCELLED,
      OrderStatus.RETURNED
  };

  /** Login email for the volume seller, same demo password as DevDataSeeder. */
  static final String VOLUME_SELLER_LOGIN_EMAIL = "volumeseller@demo.test";

  private final SellerRepository sellerRepository;
  private final BuyerRepository buyerRepository;
  private final ProductRepository productRepository;
  private final AppUserRepository appUserRepository;
  private final PasswordEncoder passwordEncoder;
  private final JdbcTemplate jdbcTemplate;
  private final TransactionTemplate transactionTemplate;

  @Value("${seed.volume.enabled:false}")
  private boolean enabled;

  @Value("${app.demo-password:demo1234}")
  private String demoPassword;

  @Override
  public void run(String... args) {
    if (!enabled) {
      return;
    }
    if (sellerRepository.findByName(VOLUME_SELLER_NAME).isPresent()) {
      log.info("Volume seed skipped: '{}' seller already exists", VOLUME_SELLER_NAME);
      return;
    }
    long startNanos = System.nanoTime();
    log.info("Volume seed started: {} orders over {} days", VOLUME_ORDERS, SPREAD_DAYS);
    seed();
    long elapsedSeconds = (System.nanoTime() - startNanos) / 1_000_000_000L;
    log.info("Volume seed done: {} orders inserted in {}s", VOLUME_ORDERS, elapsedSeconds);
  }

  private void seed() {
    Seller volumeSeller = sellerRepository.save(new Seller(UUID.randomUUID(), VOLUME_SELLER_NAME));
    UUID sellerId = volumeSeller.getId();

    String passwordHash = passwordEncoder.encode(demoPassword);
    appUserRepository.save(new AppUser(UUID.randomUUID(), VOLUME_SELLER_LOGIN_EMAIL, passwordHash,
        AppUserRole.SELLER, sellerId));
    log.info("Volume seed login user: {} (password from APP_DEMO_PASSWORD, default demo1234)",
        VOLUME_SELLER_LOGIN_EMAIL);

    List<Buyer> buyers = new ArrayList<>();
    for (int i = 0; i < VOLUME_BUYERS_PER_SELLER; i++) {
      buyers.add(new Buyer(UUID.randomUUID(), sellerId, "Comprador Vol " + (i + 1),
          "comprador.vol" + (i + 1) + "@example.com", null));
    }
    buyerRepository.saveAll(buyers);

    List<Product> products = new ArrayList<>();
    for (int i = 0; i < VOLUME_PRODUCTS_PER_SELLER; i++) {
      BigDecimal price = BigDecimal.valueOf(randomPricePesos());
      products.add(new Product(UUID.randomUUID(), sellerId, "Producto Vol " + (i + 1), price, 999));
    }
    productRepository.saveAll(products);

    OffsetDateTime now = OffsetDateTime.now();
    int batches = VOLUME_ORDERS / BATCH_SIZE;
    for (int batch = 0; batch < batches; batch++) {
      transactionTemplate.executeWithoutResult(tx -> insertBatch(sellerId, buyers, products, now));
      if ((batch + 1) % 5 == 0 || batch == batches - 1) {
        log.info("Volume seed progress: {}/{} orders", (batch + 1) * BATCH_SIZE, VOLUME_ORDERS);
      }
    }
  }

  private static long randomPricePesos() {
    // Whole-peso prices across a wide range (50.00 .. 500,000.00 ARS).
    return ThreadLocalRandom.current().nextLong(50L, 500_000L);
  }

  private void insertBatch(UUID sellerId, List<Buyer> buyers, List<Product> products,
      OffsetDateTime now) {
    List<Object[]> orderRows = new ArrayList<>(BATCH_SIZE);
    List<Object[]> itemRows = new ArrayList<>(BATCH_SIZE * 2);
    ThreadLocalRandom random = ThreadLocalRandom.current();

    for (int i = 0; i < BATCH_SIZE; i++) {
      UUID orderId = UUID.randomUUID();
      UUID buyerId = buyers.get(random.nextInt(buyers.size())).getId();
      OrderStatus status = STATUS_POOL[random.nextInt(STATUS_POOL.length)];
      OffsetDateTime createdAt = now
          .minus(random.nextLong(SPREAD_HOURS + 1), ChronoUnit.HOURS)
          .minus(random.nextLong(60), ChronoUnit.MINUTES);
      orderRows.add(new Object[] {
          orderId, sellerId, buyerId, status.name(), "ARS", Timestamp.from(createdAt.toInstant()), 0L
      });
      int itemCount = 1 + random.nextInt(3);
      for (int j = 0; j < itemCount; j++) {
        Product product = products.get(random.nextInt(products.size()));
        itemRows.add(new Object[] {
            UUID.randomUUID(), sellerId, orderId, product.getId(),
            1 + random.nextInt(2), product.getPriceArs()
        });
      }
    }

    jdbcTemplate.batchUpdate(
        "INSERT INTO orders (id, seller_id, buyer_id, status, currency, created_at, version)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?)",
        orderRows);
    jdbcTemplate.batchUpdate(
        "INSERT INTO order_items (id, seller_id, order_id, product_id, quantity, unit_price_ars)"
            + " VALUES (?, ?, ?, ?, ?, ?)",
        itemRows);
  }
}

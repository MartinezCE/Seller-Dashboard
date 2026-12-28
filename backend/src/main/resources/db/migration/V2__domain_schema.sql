-- Domain schema: sellers, buyers, products, orders, order_items, questions, notifications.
-- Convention: every business table carries seller_id; relationships between business tables
-- use composite foreign keys that include seller_id, so cross-seller references are rejected
-- by the schema. Primary keys are the entity id alone; (id, seller_id) is UNIQUE so the
-- composite foreign keys have a unique target to reference.

CREATE TABLE sellers (
    id          UUID PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE buyers (
    id          UUID PRIMARY KEY,
    seller_id   UUID NOT NULL REFERENCES sellers (id),
    full_name   VARCHAR(160) NOT NULL,
    email       VARCHAR(254),
    phone       VARCHAR(40),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, seller_id)
);
CREATE INDEX idx_buyers_seller ON buyers (seller_id);

CREATE TABLE products (
    id          UUID PRIMARY KEY,
    seller_id   UUID NOT NULL REFERENCES sellers (id),
    title       VARCHAR(200) NOT NULL,
    price_ars   NUMERIC(14, 2) NOT NULL CHECK (price_ars >= 0),
    stock       INTEGER NOT NULL CHECK (stock >= 0),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, seller_id)
);
CREATE INDEX idx_products_seller ON products (seller_id);

CREATE TABLE orders (
    id              UUID PRIMARY KEY,
    seller_id       UUID NOT NULL REFERENCES sellers (id),
    buyer_id        UUID NOT NULL,
    status          VARCHAR(20) NOT NULL CHECK (status IN
                        ('CREATED', 'PAID', 'PREPARING', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'RETURNED')),
    currency        VARCHAR(3) NOT NULL DEFAULT 'ARS',
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (id, seller_id),
    FOREIGN KEY (buyer_id, seller_id) REFERENCES buyers (id, seller_id)
);
CREATE INDEX idx_orders_seller_created_status ON orders (seller_id, created_at, status);
CREATE INDEX idx_orders_seller_buyer ON orders (seller_id, buyer_id);

CREATE TABLE order_items (
    id              UUID PRIMARY KEY,
    seller_id       UUID NOT NULL,
    order_id        UUID NOT NULL,
    product_id      UUID NOT NULL,
    quantity        INTEGER NOT NULL CHECK (quantity > 0),
    unit_price_ars  NUMERIC(14, 2) NOT NULL CHECK (unit_price_ars >= 0),
    UNIQUE (id, seller_id),
    UNIQUE (id, order_id),
    FOREIGN KEY (order_id, seller_id) REFERENCES orders (id, seller_id),
    FOREIGN KEY (product_id, seller_id) REFERENCES products (id, seller_id)
);
CREATE INDEX idx_order_items_order ON order_items (order_id, seller_id);

CREATE TABLE questions (
    id              UUID PRIMARY KEY,
    seller_id       UUID NOT NULL,
    order_id        UUID NOT NULL,
    order_item_id   UUID,
    question_text   VARCHAR(2000) NOT NULL,
    answer_text     VARCHAR(2000),
    status          VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'RESOLVED')),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    answered_at     TIMESTAMP WITH TIME ZONE,
    UNIQUE (id, seller_id),
    FOREIGN KEY (order_id, seller_id) REFERENCES orders (id, seller_id),
    FOREIGN KEY (order_item_id, order_id) REFERENCES order_items (id, order_id)
);
CREATE INDEX idx_questions_seller_created ON questions (seller_id, created_at);
CREATE INDEX idx_questions_order ON questions (order_id, seller_id);

CREATE TABLE notifications (
    id              UUID PRIMARY KEY,
    seller_id       UUID NOT NULL,
    question_id     UUID NOT NULL,
    channel         VARCHAR(30) NOT NULL,
    level           VARCHAR(20) NOT NULL CHECK (level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status          VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts        INTEGER NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at         TIMESTAMP WITH TIME ZONE,
    UNIQUE (id, seller_id),
    FOREIGN KEY (question_id, seller_id) REFERENCES questions (id, seller_id)
);
CREATE INDEX idx_notifications_question ON notifications (question_id, seller_id);

-- Login users, separate from the business domain (not sellers nor buyers).
-- Rule: seller_id is mandatory when role = SELLER and must be null when role = OPS.

CREATE TABLE app_users (
    id              UUID PRIMARY KEY,
    email           VARCHAR(254) NOT NULL UNIQUE,
    password_hash   VARCHAR(72) NOT NULL,
    role            VARCHAR(10) NOT NULL CHECK (role IN ('SELLER', 'OPS')),
    seller_id       UUID REFERENCES sellers (id),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((role = 'SELLER' AND seller_id IS NOT NULL) OR (role = 'OPS' AND seller_id IS NULL))
);
CREATE INDEX idx_app_users_seller ON app_users (seller_id);

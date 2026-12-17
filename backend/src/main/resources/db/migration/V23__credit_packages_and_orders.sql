-- Kredi paketi satışı (odeme_ve_paket_plani.md, P1). Tutarlar kuruş cinsinden tam sayıdır.
-- Kart verisi hiçbir tabloda tutulmaz; ödeme sağlayıcının yalnızca işlem kimliği saklanır.

-- Satılan paketler. Fiyatlar onaylanana kadar (P0) hepsi kapalıdır; kapalı paket satın alınamaz.
CREATE TABLE credit_packages (
    id                BIGSERIAL PRIMARY KEY,
    code              VARCHAR(50)  UNIQUE NOT NULL,
    name              VARCHAR(100) NOT NULL,
    story_credits     INT          NOT NULL CHECK (story_credits > 0),
    price_kurus       INT          NOT NULL CHECK (price_kurus > 0),
    currency          VARCHAR(3)   NOT NULL DEFAULT 'TRY',
    is_active         BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_order        INT          NOT NULL DEFAULT 0,
    google_product_id VARCHAR(100) UNIQUE,
    apple_product_id  VARCHAR(100) UNIQUE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO credit_packages (code, name, story_credits, price_kurus, sort_order) VALUES
 ('SMALL', 'Küçük paket', 5, 4990, 1),
 ('MEDIUM', 'Orta paket', 15, 12990, 2),
 ('LARGE', 'Büyük paket', 40, 29990, 3);

-- Her satın alma girişimi. Hesap silinince sipariş mali kayıt olarak kalır ama kişiyle bağı kopar.
CREATE TABLE payment_orders (
    id                  BIGSERIAL PRIMARY KEY,
    order_no            VARCHAR(40) UNIQUE NOT NULL,
    parent_id           BIGINT      REFERENCES parents (id) ON DELETE SET NULL,
    channel             VARCHAR(20) NOT NULL CHECK (channel IN ('IYZICO', 'GOOGLE_PLAY', 'APPLE')),
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'EXPIRED', 'REFUNDED')),
    amount_kurus        INT         NOT NULL CHECK (amount_kurus > 0),
    currency            VARCHAR(3)  NOT NULL,
    provider_payment_id VARCHAR(200),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    paid_at             TIMESTAMPTZ,
    refunded_at         TIMESTAMPTZ,
    -- bir sağlayıcı ödemesi yalnızca bir siparişi karşılayabilir
    CONSTRAINT uq_payment_orders_provider UNIQUE (channel, provider_payment_id),
    CONSTRAINT ck_payment_orders_paid CHECK (status NOT IN ('PAID', 'REFUNDED')
                                             OR (provider_payment_id IS NOT NULL AND paid_at IS NOT NULL))
);
CREATE INDEX idx_payment_orders_parent ON payment_orders (parent_id, created_at DESC);
CREATE INDEX idx_payment_orders_status ON payment_orders (status, created_at);

-- Sipariş kalemi: ad, kredi ve fiyat sipariş anında dondurulur; paket sonradan değişse geçmiş sipariş bozulmaz.
CREATE TABLE payment_order_items (
    id               BIGSERIAL PRIMARY KEY,
    order_id         BIGINT       NOT NULL REFERENCES payment_orders (id) ON DELETE CASCADE,
    package_id       BIGINT       NOT NULL REFERENCES credit_packages (id),
    name             VARCHAR(100) NOT NULL,
    story_credits    INT          NOT NULL CHECK (story_credits > 0),
    unit_price_kurus INT          NOT NULL CHECK (unit_price_kurus > 0),
    quantity         INT          NOT NULL DEFAULT 1 CHECK (quantity > 0)
);
CREATE INDEX idx_payment_order_items_order ON payment_order_items (order_id);

-- Siparişin olay günlüğü (yalnızca eklenir).
CREATE TABLE payment_events (
    id         BIGSERIAL PRIMARY KEY,
    order_id   BIGINT       NOT NULL REFERENCES payment_orders (id) ON DELETE CASCADE,
    event_type VARCHAR(40)  NOT NULL,
    detail     VARCHAR(500),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_payment_events_order ON payment_events (order_id, created_at);

-- Ödeme iadesinde kredi zaten harcanmışsa bakiye eksiye düşmez; fark borç yazılır ve sonraki yüklemelerden kapanır.
ALTER TABLE credit_wallets
    ADD COLUMN story_credit_debt INT NOT NULL DEFAULT 0 CHECK (story_credit_debt >= 0);

-- Bir sipariş için en çok bir yükleme (PURCHASE) ve bir geri alma (REVERSAL) yazılabilir.
ALTER TABLE credit_transactions
    ADD COLUMN order_id BIGINT REFERENCES payment_orders (id) ON DELETE SET NULL;
CREATE UNIQUE INDEX uq_credit_transactions_order ON credit_transactions (order_id, transaction_type)
    WHERE order_id IS NOT NULL;

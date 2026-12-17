-- Onaylanan kredi paketleri (odeme_ve_paket_plani.md, bölüm 3) ve ödeme sayfası belirteci.

-- list_price_kurus: üstü çizili fiyat; yalnızca app.payments.show-list-price açıkken gösterilir.
ALTER TABLE credit_packages
    ADD COLUMN list_price_kurus INT,
    ADD COLUMN badge VARCHAR(40),
    ADD CONSTRAINT chk_credit_packages_list_price CHECK (list_price_kurus > price_kurus);

-- Eski taslak paketler silinmez: siparişlere bağlı olabilirler.
UPDATE credit_packages SET is_active = FALSE WHERE code IN ('SMALL', 'MEDIUM', 'LARGE');

-- Hepsi kapalı başlar; satışa açmak ayrı bir yönetici işlemidir.
INSERT INTO credit_packages (code, name, story_credits, price_kurus, list_price_kurus, badge, sort_order, is_active) VALUES
    ('STARTER',  'Başlangıç Paketi', 10,  9900,  NULL, NULL,             1, FALSE),
    ('ECONOMY',  'Ekonomik Paket',   30, 25500, 30000, '%15 İndirim',    2, FALSE),
    ('ADVANCED', 'Gelişmiş Paket',   50, 40000, 50000, 'En Avantajlı',   3, FALSE);

-- Ödeme sayfasının sağlayıcıdaki belirteci (iyzico "token"). Geri dönüş ve bildirim siparişi bununla bulur;
-- yalnızca bizim kayıtlı belirteçlerimiz için sağlayıcıya sorgu gönderilir.
ALTER TABLE payment_orders ADD COLUMN provider_token VARCHAR(200) UNIQUE;

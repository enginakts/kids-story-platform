-- Paketlerin süresi ve Keşfet reklamı.
-- Başlangıç 3 ay, Ekonomik 6 ay, Gelişmiş 12 ay geçerlidir; Keşfet yalnızca Gelişmiş Paket'te reklamsızdır.
ALTER TABLE credit_packages
    ADD COLUMN validity_months INT NOT NULL DEFAULT 12 CHECK (validity_months > 0),
    ADD COLUMN ad_free BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE credit_packages SET validity_months = CASE code WHEN 'STARTER' THEN 3 WHEN 'ECONOMY' THEN 6 ELSE 12 END, ad_free = (code = 'ADVANCED');

-- Süre sipariş açılırken dondurulur: paket sonradan değişse de alınan süre değişmez.
ALTER TABLE payment_order_items ADD COLUMN validity_months INT NOT NULL DEFAULT 12 CHECK (validity_months > 0);
UPDATE payment_order_items i SET validity_months = p.validity_months FROM credit_packages p WHERE p.id = i.package_id;

-- Planın bitişi; ödeme işlenince yazılır. Hesabın planı, süresi geçmemiş ödenmiş siparişlerdir.
ALTER TABLE payment_orders ADD COLUMN valid_until TIMESTAMPTZ;
UPDATE payment_orders o SET valid_until = o.paid_at + make_interval(months => (SELECT max(i.validity_months) FROM payment_order_items i WHERE i.order_id = o.id))
WHERE o.paid_at IS NOT NULL;

-- Bakiyenin plan bitince silinecek kısmı. Hediye ve yönetici kredileri buna girmez, süresizdir.
ALTER TABLE credit_wallets ADD COLUMN plan_credit_balance INT NOT NULL DEFAULT 0 CHECK (plan_credit_balance >= 0);
UPDATE credit_wallets w SET plan_credit_balance = least(w.story_credit_balance, coalesce((
    SELECT sum(t.story_credit_amount) FROM credit_transactions t WHERE t.wallet_id = w.id AND t.transaction_type = 'PURCHASE'), 0));

-- Masal hazırlanamazsa kredi, harcandığı yere (plan ya da hediye) döner.
ALTER TABLE credit_transactions ADD COLUMN from_plan BOOLEAN NOT NULL DEFAULT FALSE;

-- Paketlerin çocuk profili sınırı. Ücretsiz planın sınırı subscription_plans.max_child_profiles'tadır (2).
-- Satın alınmış en yüksek paketin sınırı hesapta kalıcı geçerlidir.
ALTER TABLE credit_packages ADD COLUMN max_child_profiles INT NOT NULL DEFAULT 2 CHECK (max_child_profiles > 0);
UPDATE credit_packages SET max_child_profiles = CASE code WHEN 'STARTER' THEN 3 WHEN 'ECONOMY' THEN 5 WHEN 'ADVANCED' THEN 10 ELSE 3 END;

-- Yönetici girişinin ikinci adımı: doğrulama uygulamasının kodu (TOTP) ve tek kullanımlık kurtarma kodları.
CREATE TABLE admin_two_step (
    admin_id   BIGINT PRIMARY KEY REFERENCES admins (id) ON DELETE CASCADE,
    secret     TEXT        NOT NULL,                             -- şifreli (anahtar JWT_SECRET'tan türetilir)
    enrollment UUID        NOT NULL DEFAULT gen_random_uuid(),   -- yeniden kurulunca eski oturumlar düşer
    last_step  BIGINT      NOT NULL,                             -- aynı kod ikinci kez kullanılamaz
    enabled_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE admin_recovery_codes (
    admin_id  BIGINT      NOT NULL REFERENCES admin_two_step (admin_id) ON DELETE CASCADE,
    code_hash VARCHAR(64) NOT NULL,
    PRIMARY KEY (admin_id, code_hash)
);

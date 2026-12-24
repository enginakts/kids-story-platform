-- Anahtar ve kota olayları (yönetim > Kullanım): anahtar kapandı, bütün anahtarların kotası doldu.
CREATE TABLE api_key_events (
    id         BIGSERIAL PRIMARY KEY,
    service    VARCHAR(50)  NOT NULL,
    slot       INT,
    kind       VARCHAR(20)  NOT NULL CHECK (kind IN ('CLOSED', 'EXHAUSTED')),
    reason     VARCHAR(200),
    reopen_at  TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_api_key_events_created ON api_key_events (created_at DESC);

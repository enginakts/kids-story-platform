-- Google ile giriş.
-- google_subject: Google hesabının değişmeyen kimliği. password_set: ebeveyn kendi parolasını belirledi mi (Google ile açılan
-- hesapta parola yoktur). google_confirmed_at: son Google girişi; parolasız hesapta silme gibi işlemler bununla onaylanır.
ALTER TABLE parents ADD COLUMN google_subject VARCHAR(255) UNIQUE;
ALTER TABLE parents ADD COLUMN password_set BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE parents ADD COLUMN google_confirmed_at TIMESTAMPTZ;

-- Uygulamadan başlatılan Google girişi tarayıcıda biter; sonuç uygulamaya tek kullanımlık kodla döner.
-- Yalnızca özetler yazılır. Süresi dolan satırlar yeni giriş başlatılırken silinir.
CREATE TABLE google_app_logins (
    id BIGSERIAL PRIMARY KEY,
    ticket_hash VARCHAR(64) NOT NULL UNIQUE,
    secret_hash VARCHAR(64) NOT NULL,
    code_hash VARCHAR(64) UNIQUE,
    parent_id BIGINT REFERENCES parents(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_google_app_logins_expires ON google_app_logins(expires_at);
CREATE INDEX idx_google_app_logins_parent ON google_app_logins(parent_id);

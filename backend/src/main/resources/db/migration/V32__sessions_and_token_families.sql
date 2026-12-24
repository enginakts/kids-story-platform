-- Oturum sürümü: parola değişince ya da "her yerden çıkış" yapılınca artar. Web oturumları ve erişim belirteçleri bu
-- sürümü taşır; sürümü eski olan bir sonraki istekte kapanır.
ALTER TABLE parents ADD COLUMN session_version INTEGER NOT NULL DEFAULT 0;

-- Yenileme belirteci ailesi: tek bir girişten (cihazdan) türeyen belirteçler. Çalınmış belirteç yeniden kullanılırsa
-- yalnızca o cihazın oturumu kapanır. Eski kayıtların her biri kendi ailesidir.
ALTER TABLE refresh_tokens ADD COLUMN family_id UUID NOT NULL DEFAULT gen_random_uuid();
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens(family_id) WHERE revoked_at IS NULL;

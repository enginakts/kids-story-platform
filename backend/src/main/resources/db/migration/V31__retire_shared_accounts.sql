-- Eskiden parolaları depoda yazılı olan hazır geliştirme hesapları kapatılır ve parolaları geçersiz yapılır.
-- Verileri (masallar) silinmez; gerekirse süper yönetici hesabı yeniden açıp parola bağlantısı gönderebilir.
UPDATE admins SET is_active = FALSE, password_hash = '!', updated_at = now()
WHERE (username = 'superadmin' AND email = 'admin@example.com') OR (username = 'yonetici' AND email = 'yonetici@example.com');

UPDATE refresh_tokens SET revoked_at = now()
WHERE revoked_at IS NULL
  AND parent_id IN (SELECT id FROM parents WHERE email IN ('deneme.ebeveyn@example.com', 'tasarim@example.com'));

UPDATE parents SET is_active = FALSE, password_hash = '!', updated_at = now()
WHERE email IN ('deneme.ebeveyn@example.com', 'tasarim@example.com');

-- (1) Masalda kullanılan çocuk adı masalla saklanır: profil sonradan yeniden adlandırılsa ya da silinse de Keşfet'te ad gizlenebilir.
ALTER TABLE stories ADD COLUMN child_name VARCHAR(100);
UPDATE stories s SET child_name = c.name FROM child_profiles c WHERE c.id = s.child_id;

-- (2) Paylaşırken ebeveynin seçimi: gerçek adla mı, gizlenerek mi. Var olan paylaşımlar gizli sayılır.
ALTER TABLE stories ADD COLUMN share_real_name BOOLEAN NOT NULL DEFAULT FALSE;

-- (3) Kaldırılan çocuk profili silinir; kaydedilmiş masalları kalır. Sahipsiz masal da bildirim sonrası incelemeye düşebilmeli.
ALTER TABLE stories DROP CONSTRAINT chk_stories_owner_or_published;
ALTER TABLE stories ADD CONSTRAINT chk_stories_owner_or_reviewable CHECK (
    parent_id IS NOT NULL OR published_at IS NOT NULL OR moderation_status IN ('PENDING', 'REJECTED')
);

-- Yayındaki kişiselleştirilmiş masalın metninde bugünkü ad hiç geçmiyorsa çocuk sonradan yeniden adlandırılmış olabilir ve
-- eski ad görünüyor olabilir: masal yeniden onaylanana kadar Keşfet'ten kalkar.
UPDATE stories s SET published_at = NULL, moderation_status = 'PENDING'
WHERE s.published_at IS NOT NULL AND s.personalized_used AND s.child_name IS NOT NULL
  AND position(lower(s.child_name) IN lower(s.title)) = 0
  AND NOT EXISTS (SELECT 1 FROM story_scenes sc WHERE sc.story_id = s.id AND position(lower(s.child_name) IN lower(sc.scene_text)) > 0);

-- Önceden kaldırılmış (pasif) profillerin verileri de silinir; hazırlanmakta olan masalı varsa dokunulmaz.
DELETE FROM child_profiles c WHERE NOT c.is_active
  AND NOT EXISTS (SELECT 1 FROM stories s WHERE s.child_id = c.id AND s.status IN ('PENDING', 'GENERATING'));

-- (4) Aynı isteğin iki kez gelmesi (çift dokunma, bağlantı kopması) ikinci masalı açmaz ve ikinci krediyi harcamaz.
ALTER TABLE stories ADD COLUMN request_key VARCHAR(64);
CREATE UNIQUE INDEX uq_stories_request_key ON stories(parent_id, request_key) WHERE request_key IS NOT NULL;

-- (5) Sayfalı masal listesi
CREATE INDEX idx_stories_saved_list ON stories(parent_id, created_at DESC, id DESC) WHERE saved_at IS NOT NULL;

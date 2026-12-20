-- Ebeveynin uygulama içinden bildirdiği masallar (Google Play: yapay zekâ içeriği için bildirme yolu zorunlu).
-- Aynı ebeveyn aynı masalı yeniden bildirirse kayıt güncellenir. Masal ya da hesap silinince bildirim de silinir.
CREATE TABLE story_reports (
    id         BIGSERIAL    PRIMARY KEY,
    story_id   BIGINT       NOT NULL REFERENCES stories (id) ON DELETE CASCADE,
    parent_id  BIGINT       NOT NULL REFERENCES parents (id) ON DELETE CASCADE,
    reason     VARCHAR(20)  NOT NULL CHECK (reason IN ('INAPPROPRIATE', 'SCARY', 'IMAGE', 'OTHER')),
    note       VARCHAR(500),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (story_id, parent_id)
);

CREATE INDEX story_reports_story_idx ON story_reports (story_id);

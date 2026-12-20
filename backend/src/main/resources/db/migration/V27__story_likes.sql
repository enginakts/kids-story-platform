-- Reels: paylaşılan masalların beğenileri. Beğeni yalnızca sayı olarak gösterilir; kimin beğendiği kimseye gösterilmez.
CREATE TABLE story_likes (
    story_id   BIGINT NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
    parent_id  BIGINT NOT NULL REFERENCES parents(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (story_id, parent_id)
);
CREATE INDEX idx_story_likes_parent ON story_likes(parent_id);

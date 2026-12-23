package com.kidstory.backend.service;

import com.kidstory.backend.dto.ReelResponse;
import com.kidstory.backend.dto.StoryDetailResponse;
import com.kidstory.backend.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reels: ebeveynlerin paylaştığı ve yöneticinin onayladığı masalların akışı (yalnızca giriş yapmış ebeveynler görür).
 * Yayında olma koşulu veritabanında da korunur: published_at yalnızca PUBLIC + APPROVED + COMPLETED masalda dolu olabilir.
 */
@Service
@RequiredArgsConstructor
public class ReelService {

    public static final int PAGE_SIZE = 10;
    static final String NEUTRAL_NAME = ProfileService.NEUTRAL_NAME;
    private static final String PUBLISHED = "s.published_at IS NOT NULL AND s.saved_at IS NOT NULL";

    public record MediaFile(Resource resource, String mimeType) {}

    private final JdbcTemplate jdbc;
    private final MediaStorage storage;

    /** page: 0'dan başlar; en yeni paylaşılan önce. */
    @Transactional(readOnly = true)
    public List<ReelResponse> feed(Long viewerId, int page) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT s.id, s.title, s.theme, s.narration_style, s.total_scenes, s.personalized_used, s.published_at, s.parent_id,
                       s.primary_character_id, s.primary_location_id, c.name AS child_name,
                       ch.name AS hero_name, ch.species AS hero_species, l.name AS location_name,
                       (SELECT count(*) FROM story_likes k WHERE k.story_id = s.id) AS likes,
                       EXISTS (SELECT 1 FROM story_likes k WHERE k.story_id = s.id AND k.parent_id = ?) AS liked
                FROM stories s
                JOIN character_bibles ch ON ch.id = s.primary_character_id
                JOIN location_bibles l ON l.id = s.primary_location_id
                LEFT JOIN child_profiles c ON c.id = s.child_id
                WHERE\s""" + PUBLISHED + " ORDER BY s.published_at DESC, s.id DESC LIMIT ? OFFSET ?",
                viewerId, PAGE_SIZE, Math.max(0, page) * PAGE_SIZE);
        List<ReelResponse> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            out.add(toReel(r, viewerId));
        }
        return out;
    }

    @Transactional
    public int like(Long viewerId, Long storyId, boolean on) {
        published(storyId);
        if (on) {
            jdbc.update("INSERT INTO story_likes (story_id, parent_id) VALUES (?, ?) ON CONFLICT DO NOTHING", storyId, viewerId);
        } else {
            jdbc.update("DELETE FROM story_likes WHERE story_id = ? AND parent_id = ?", storyId, viewerId);
        }
        Integer likes = jdbc.queryForObject("SELECT count(*) FROM story_likes WHERE story_id = ?", Integer.class, storyId);
        return likes == null ? 0 : likes;
    }

    @Transactional(readOnly = true)
    public MediaFile image(Long storyId, int sceneNumber) {
        published(storyId);
        String key = sceneColumn(storyId, sceneNumber, "image_url");
        Resource resource = storage.load(key).orElseThrow(() -> new NotFoundException("Resim bulunamadı"));
        return new MediaFile(resource, key.endsWith(".png") ? "image/png" : key.endsWith(".webp") ? "image/webp" : "image/jpeg");
    }

    /** Kişiselleştirilmiş masalın asıl sesi çocuğun adını okuduğu için paylaşılmaz; onun yerine Keşfet sesi çalınır. */
    @Transactional(readOnly = true)
    public MediaFile audio(Long storyId, int sceneNumber) {
        Map<String, Object> story = published(storyId);
        // Kişiselleştirilmiş masalda adı "Minik" okunan Keşfet sesi (V30) çalınır; asıl ses çocuğun adını okur
        String key = sceneColumn(storyId, sceneNumber, Boolean.TRUE.equals(story.get("personalized_used")) ? "reel_audio_url" : "audio_url");
        Resource resource = storage.load(key).orElseThrow(() -> new NotFoundException("Ses bulunamadı"));
        return new MediaFile(resource, key.endsWith(".wav") ? "audio/wav" : "audio/mpeg");
    }

    private Map<String, Object> published(Long storyId) {
        return jdbc.queryForList("SELECT s.id, s.personalized_used FROM stories s WHERE s.id = ? AND " + PUBLISHED, storyId)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
    }

    private String sceneColumn(Long storyId, int sceneNumber, String column) {
        return jdbc.queryForList("SELECT " + column + " FROM story_scenes WHERE story_id = ? AND scene_number = ? AND "
                        + column + " IS NOT NULL", String.class, storyId, sceneNumber)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Bulunamadı"));
    }

    private ReelResponse toReel(Map<String, Object> r, Long viewerId) {
        long id = ((Number) r.get("id")).longValue();
        boolean personalized = Boolean.TRUE.equals(r.get("personalized_used"));
        String childName = (String) r.get("child_name");
        String name = personalized && childName != null && !childName.isBlank() ? childName.strip() : null;
        List<ReelResponse.Scene> scenes = jdbc.query("""
                        SELECT scene_number, scene_text, image_url, audio_url, audio_duration_seconds, reel_audio_url, reel_audio_duration_seconds
                        FROM story_scenes WHERE story_id = ? ORDER BY scene_number""",
                (s, i) -> {
                    int n = s.getInt("scene_number");
                    String prefix = personalized ? "reel_" : "";
                    boolean audio = s.getString(prefix + "audio_url") != null;
                    return new ReelResponse.Scene(n, anonymize(s.getString("scene_text"), name),
                            s.getString("image_url") == null ? null : "/api/v1/reels/" + id + "/scenes/" + n + "/image",
                            audio ? "/api/v1/reels/" + id + "/scenes/" + n + "/audio" : null,
                            audio ? s.getBigDecimal(prefix + "audio_duration_seconds") : null);
                }, id);
        List<Long> sides = jdbc.queryForList("SELECT character_id FROM story_characters WHERE story_id = ? ORDER BY id", Long.class, id);
        String length = java.util.Arrays.stream(com.kidstory.backend.entity.StoryEnums.Length.values())
                .filter(l -> l.scenes() == ((Number) r.get("total_scenes")).intValue()).map(Enum::name).findFirst().orElse(null);
        StoryDetailResponse.Recipe recipe = new StoryDetailResponse.Recipe(null, ((Number) r.get("primary_character_id")).longValue(),
                sides, ((Number) r.get("primary_location_id")).longValue(), (String) r.get("theme"), (String) r.get("narration_style"),
                length, personalized);
        Object parent = r.get("parent_id");
        return new ReelResponse(id, anonymize((String) r.get("title"), name),
                StoryCatalog.theme(com.kidstory.backend.entity.StoryEnums.Theme.valueOf((String) r.get("theme"))),
                (String) r.get("hero_name"), (String) r.get("hero_species"), (String) r.get("location_name"), scenes,
                ((Number) r.get("likes")).intValue(), Boolean.TRUE.equals(r.get("liked")),
                parent != null && ((Number) parent).longValue() == viewerId, ((Timestamp) r.get("published_at")).toInstant(), recipe);
    }

    static String anonymize(String text, String childName) {
        return text == null || childName == null ? text : ChildNamePersonalizer.apply(text, childName, NEUTRAL_NAME);
    }
}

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
 * Reels: ebeveynlerin paylaştığı ve yöneticinin onayladığı masalların akışı (yalnızca kredi paketi almış ebeveynler görür).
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
    private final BillingService billing;

    /** page: 0'dan başlar; en yeni paylaşılan önce. */
    @Transactional(readOnly = true)
    public List<ReelResponse> feed(Long viewerId, int page) {
        billing.requirePlan(viewerId);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT s.id, s.title, s.theme, s.narration_style, s.total_scenes, s.personalized_used, s.published_at, s.parent_id,
                       s.primary_character_id, s.primary_location_id, s.share_real_name, s.child_name, c.name AS current_child_name,
                       ch.name AS hero_name, ch.species AS hero_species, l.name AS location_name,
                       (SELECT count(*) FROM story_likes k WHERE k.story_id = s.id) AS likes,
                       EXISTS (SELECT 1 FROM story_likes k WHERE k.story_id = s.id AND k.parent_id = ?) AS liked
                FROM stories s
                JOIN character_bibles ch ON ch.id = s.primary_character_id
                JOIN location_bibles l ON l.id = s.primary_location_id
                LEFT JOIN child_profiles c ON c.id = s.child_id
                WHERE\s""" + PUBLISHED + " ORDER BY s.published_at DESC, s.id DESC LIMIT ? OFFSET ?",
                viewerId, PAGE_SIZE, Math.max(0, page) * PAGE_SIZE);
        Media media = media(rows);
        List<ReelResponse> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            out.add(toReel(r, media, viewerId));
        }
        return out;
    }

    @Transactional
    public int like(Long viewerId, Long storyId, boolean on) {
        billing.requirePlan(viewerId);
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
    public MediaFile image(Long viewerId, Long storyId, int sceneNumber) {
        billing.requirePlan(viewerId);
        published(storyId);
        String key = sceneColumn(storyId, sceneNumber, "image_url");
        Resource resource = storage.load(key).orElseThrow(() -> new NotFoundException("Resim bulunamadı"));
        return new MediaFile(resource, key.endsWith(".png") ? "image/png" : key.endsWith(".webp") ? "image/webp" : "image/jpeg");
    }

    /** Ad gizleniyorsa asıl ses (çocuğun adını okur) paylaşılmaz; onun yerine Keşfet sesi çalınır. */
    @Transactional(readOnly = true)
    public MediaFile audio(Long viewerId, Long storyId, int sceneNumber) {
        billing.requirePlan(viewerId);
        Map<String, Object> story = published(storyId);
        String key = sceneColumn(storyId, sceneNumber, hidesName(story) ? "reel_audio_url" : "audio_url");
        Resource resource = storage.load(key).orElseThrow(() -> new NotFoundException("Ses bulunamadı"));
        return new MediaFile(resource, key.endsWith(".wav") ? "audio/wav" : "audio/mpeg");
    }

    private Map<String, Object> published(Long storyId) {
        return jdbc.queryForList("SELECT s.id, s.personalized_used, s.share_real_name FROM stories s WHERE s.id = ? AND " + PUBLISHED, storyId)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
    }

    private String sceneColumn(Long storyId, int sceneNumber, String column) {
        return jdbc.queryForList("SELECT " + column + " FROM story_scenes WHERE story_id = ? AND scene_number = ? AND "
                        + column + " IS NOT NULL", String.class, storyId, sceneNumber)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Bulunamadı"));
    }

    /** Sayfadaki bütün masalların sahneleri ve yan karakterleri, masal kimliğine göre (masal başına ayrı sorgu yapılmaz). */
    private record Media(Map<Long, List<Map<String, Object>>> scenes, Map<Long, List<Long>> sides) {
    }

    private Media media(List<Map<String, Object>> stories) {
        Object[] ids = stories.stream().map(r -> r.get("id")).toArray();
        if (ids.length == 0) {
            return new Media(Map.of(), Map.of());
        }
        String in = String.join(",", java.util.Collections.nCopies(ids.length, "?"));
        Map<Long, List<Map<String, Object>>> scenes = jdbc.queryForList("""
                        SELECT story_id, scene_number, scene_text, image_url, audio_url, audio_duration_seconds, reel_audio_url, reel_audio_duration_seconds
                        FROM story_scenes WHERE story_id IN (%s) ORDER BY story_id, scene_number""".formatted(in), ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(s -> ((Number) s.get("story_id")).longValue()));
        Map<Long, List<Long>> sides = jdbc.queryForList("SELECT story_id, character_id FROM story_characters WHERE story_id IN (" + in + ") ORDER BY id", ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(s -> ((Number) s.get("story_id")).longValue(),
                        java.util.stream.Collectors.mapping(s -> ((Number) s.get("character_id")).longValue(), java.util.stream.Collectors.toList())));
        return new Media(scenes, sides);
    }

    private ReelResponse toReel(Map<String, Object> r, Media media, Long viewerId) {
        long id = ((Number) r.get("id")).longValue();
        boolean personalized = Boolean.TRUE.equals(r.get("personalized_used"));
        boolean hidden = hidesName(r);
        // Masaldaki ad ve profil sonradan yeniden adlandırıldıysa bugünkü ad (başlıkta geçebilir)
        String[] names = Boolean.TRUE.equals(r.get("share_real_name")) ? new String[0]
                : new String[] {(String) r.get("child_name"), (String) r.get("current_child_name")};
        String prefix = hidden ? "reel_" : "";
        List<ReelResponse.Scene> scenes = media.scenes().getOrDefault(id, List.of()).stream().map(s -> {
            int n = ((Number) s.get("scene_number")).intValue();
            boolean audio = s.get(prefix + "audio_url") != null;
            String text = (String) s.get("scene_text");
            return new ReelResponse.Scene(n, hidden ? anonymize(text, names) : text,
                    s.get("image_url") == null ? null : "/api/v1/reels/" + id + "/scenes/" + n + "/image",
                    audio ? "/api/v1/reels/" + id + "/scenes/" + n + "/audio" : null,
                    audio ? (java.math.BigDecimal) s.get(prefix + "audio_duration_seconds") : null);
        }).toList();
        List<Long> sides = media.sides().getOrDefault(id, List.of());
        String length = java.util.Arrays.stream(com.kidstory.backend.entity.StoryEnums.Length.values())
                .filter(l -> l.scenes() == ((Number) r.get("total_scenes")).intValue()).map(Enum::name).findFirst().orElse(null);
        StoryDetailResponse.Recipe recipe = new StoryDetailResponse.Recipe(null, ((Number) r.get("primary_character_id")).longValue(),
                sides, ((Number) r.get("primary_location_id")).longValue(), (String) r.get("theme"), (String) r.get("narration_style"),
                length, personalized);
        Object parent = r.get("parent_id");
        return new ReelResponse(id, anonymize((String) r.get("title"), names),
                StoryCatalog.theme(com.kidstory.backend.entity.StoryEnums.Theme.valueOf((String) r.get("theme"))),
                (String) r.get("hero_name"), (String) r.get("hero_species"), (String) r.get("location_name"), scenes,
                ((Number) r.get("likes")).intValue(), Boolean.TRUE.equals(r.get("liked")),
                parent != null && ((Number) parent).longValue() == viewerId, ((Timestamp) r.get("published_at")).toInstant(), recipe);
    }

    /** Masalın metninde ve sesinde çocuğun adı geçiyor ve ebeveyn gerçek adla paylaşmayı seçmedi. */
    private static boolean hidesName(Map<String, Object> story) {
        return Boolean.TRUE.equals(story.get("personalized_used")) && !Boolean.TRUE.equals(story.get("share_real_name"));
    }

    static String anonymize(String text, String... childNames) {
        if (text == null) {
            return null;
        }
        String out = text;
        for (String name : childNames) {
            if (name != null && !name.isBlank()) {
                out = ChildNamePersonalizer.apply(out, name.strip(), NEUTRAL_NAME);
            }
        }
        return out;
    }
}

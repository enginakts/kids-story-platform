package com.kidstory.backend.service;

import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.entity.Story;
import com.kidstory.backend.entity.StoryEnums;
import com.kidstory.backend.entity.StoryModerationReview;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.AdminRepository;
import com.kidstory.backend.repository.ParentRepository;
import com.kidstory.backend.repository.StoryModerationReviewRepository;
import com.kidstory.backend.repository.StoryRepository;
import com.kidstory.backend.security.SecureTokens;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yönetim panelinin genel bakış, masal onayı ve ebeveyn listesi. Hesaplar AdminAccountService, sağlayıcılar
 * AdminProviderService, işlem kaydı AdminAuditService içindedir. Listeler sayım içerdiği için düz SQL ile okunur; her değişiklik JPA ile yapılır ve
 * admin_audit_logs tablosuna kim, ne, hangi kayıt ve hangi IP bilgisiyle yazılır.
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    public static final int MAX_CREDIT_GRANT = 50;
    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

    private final JdbcTemplate jdbc;
    private final AdminRepository admins;
    private final ParentRepository parents;
    private final StoryRepository stories;
    private final StoryModerationReviewRepository reviews;
    private final BillingService billing;
    private final AdminAuditService audit;
    private final StoryAudioService audio;
    private final MediaStorage storage;

    public record Overview(long parents, long verifiedParents, long children, long stories, long storiesThisWeek,
                           long failedStories, long pendingModeration, List<StoryRow> recentStories, List<AdminAuditService.AuditRow> recentAudits) {}

    public record StoryRow(long id, String title, String status, String moderation, String theme, String childName,
                           String parentEmail, LocalDateTime createdAt) {}

    /** text: paylaşım isteği varsa Keşfet'te görünecek hâli (ad gizleniyorsa "Minik"). */
    public record SceneRow(int number, String text, boolean hasImage) {}

    /** İnceleme sayfası: paylaşımın ad seçimi, resimlerin durumu ve gösterilen içeriğin özeti (stamp). */
    public record Review(String publicTitle, boolean personalized, boolean realName, int imagesReady, int imagesPending, int scenes, String stamp) {}

    public record ParentRow(long id, String email, String name, boolean verified, boolean active, int storyCredits,
                            int interactiveCredits, long children, long stories, String packages, LocalDateTime createdAt) {}

    public static final int PAGE_SIZE = 50;

    /** Yönetim listesinin bir sayfası (page 1'den başlar). */
    public record Page<T>(List<T> rows, int page, boolean hasNext) {
        static <T> Page<T> of(List<T> found, int page) {
            return new Page<>(found.size() > PAGE_SIZE ? found.subList(0, PAGE_SIZE) : found, page, found.size() > PAGE_SIZE);
        }
    }

    /** Masal listesindeki filtreler ve karşılık gelen koşullar. */
    private static final Map<String, String> STORY_FILTERS = Map.of(
            "all", "TRUE",
            "completed", "s.status = 'COMPLETED'",
            "running", "s.status IN ('PENDING', 'GENERATING')",
            "failed", "s.status = 'FAILED'",
            "review", "s.moderation_status = 'PENDING'",
            "reported", "EXISTS (SELECT 1 FROM story_reports r WHERE r.story_id = s.id)",
            "shared", "s.visibility = 'PUBLIC'");

    // ---------- Okuma ----------

    @Transactional(readOnly = true)
    public Overview overview() {
        return new Overview(
                count("SELECT count(*) FROM parents"),
                count("SELECT count(*) FROM parents WHERE is_email_verified"),
                count("SELECT count(*) FROM child_profiles WHERE is_active"),
                count("SELECT count(*) FROM stories"),
                count("SELECT count(*) FROM stories WHERE created_at > now() - interval '7 days'"),
                count("SELECT count(*) FROM stories WHERE status = 'FAILED'"),
                count("SELECT count(*) FROM stories WHERE moderation_status = 'PENDING'"),
                stories("all", 6, 0),
                audit.recentAudits(8));
    }

    @Transactional(readOnly = true)
    public Page<StoryRow> storyPage(String filter, int page) {
        int at = Math.clamp(page, 1, 100_000);
        return Page.of(stories(filter, PAGE_SIZE + 1, (at - 1) * PAGE_SIZE), at);
    }

    private List<StoryRow> stories(String filter, int limit, int offset) {
        String where = STORY_FILTERS.getOrDefault(filter, "TRUE");
        return jdbc.query("""
                SELECT s.id, s.title, s.status, s.moderation_status, s.theme, coalesce(c.name, s.child_name, '—') AS child_name,
                       coalesce(p.email, '[silinmiş hesap]') AS email, s.created_at
                FROM stories s LEFT JOIN child_profiles c ON c.id = s.child_id LEFT JOIN parents p ON p.id = s.parent_id
                WHERE %s ORDER BY s.created_at DESC, s.id DESC LIMIT ? OFFSET ?""".formatted(where),
                (r, i) -> new StoryRow(r.getLong("id"), r.getString("title"), r.getString("status"), r.getString("moderation_status"),
                        r.getString("theme"), r.getString("child_name"), r.getString("email"), instant(r.getTimestamp("created_at"))),
                limit, offset);
    }

    public static boolean knownStoryFilter(String filter) {
        return STORY_FILTERS.containsKey(filter);
    }

    /** Reels paylaşımı: NONE, REQUESTED (ebeveyn paylaşmak istedi) ya da PUBLISHED (akışta). */
    @Transactional(readOnly = true)
    public String shareState(long id) {
        return jdbc.queryForList("SELECT CASE WHEN published_at IS NOT NULL THEN 'PUBLISHED' WHEN visibility = 'PUBLIC' "
                + "THEN 'REQUESTED' ELSE 'NONE' END FROM stories WHERE id = ?", String.class, id).stream().findFirst().orElse("NONE");
    }

    @Transactional(readOnly = true)
    public StoryRow story(long id) {
        return jdbc.query("""
                SELECT s.id, s.title, s.status, s.moderation_status, s.theme, coalesce(c.name, s.child_name, '—') AS child_name,
                       coalesce(p.email, '[silinmiş hesap]') AS email, s.created_at
                FROM stories s LEFT JOIN child_profiles c ON c.id = s.child_id LEFT JOIN parents p ON p.id = s.parent_id WHERE s.id = ?""",
                (r, i) -> new StoryRow(r.getLong("id"), r.getString("title"), r.getString("status"), r.getString("moderation_status"),
                        r.getString("theme"), r.getString("child_name"), r.getString("email"), instant(r.getTimestamp("created_at"))),
                id).stream().findFirst().orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
    }

    @Transactional(readOnly = true)
    public List<SceneRow> scenes(long storyId) {
        Story story = stories.findById(storyId).orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
        return jdbc.query("SELECT scene_number, scene_text, image_url FROM story_scenes WHERE story_id = ? ORDER BY scene_number",
                (r, i) -> new SceneRow(r.getInt(1), story.isPersonalizedUsed() ? publicText(story, r.getString(2)) : r.getString(2),
                        r.getString(3) != null), storyId);
    }

    @Transactional(readOnly = true)
    public Review review(long storyId) {
        Story story = stories.findById(storyId).orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
        List<String> images = jdbc.query("SELECT coalesce(image_url, '') FROM story_scenes WHERE story_id = ? ORDER BY scene_number",
                (r, i) -> r.getString(1), storyId);
        return new Review(publicText(story, story.getTitle()), story.isPersonalizedUsed(), story.isShareRealName(),
                (int) images.stream().filter(k -> !k.isEmpty()).count(), pendingImages(storyId), images.size(),
                SecureTokens.hash(story.getTitle() + "|" + story.isShareRealName() + "|" + images));
    }

    /** Paylaşılan masalın metni Keşfet'te göründüğü gibi: ebeveyn gerçek adı seçmediyse çocuğun adı gizlenir. */
    private static String publicText(Story story, String text) {
        return story.getVisibility() != StoryEnums.Visibility.PUBLIC || story.isShareRealName() ? text
                : ReelService.anonymize(text, story.getChildName(), story.getChild() == null ? null : story.getChild().getName());
    }

    private int pendingImages(long storyId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM generation_jobs WHERE story_id = ? AND job_type = 'SCENE_IMAGE' "
                + "AND status IN ('QUEUED', 'RUNNING')", Integer.class, storyId);
        return n == null ? 0 : n;
    }

    /** İnceleme sayfasındaki sahne resmi. */
    @Transactional(readOnly = true)
    public StoryImageService.ImageFile sceneImage(long storyId, int sceneNumber) {
        String key = jdbc.query("SELECT image_url FROM story_scenes WHERE story_id = ? AND scene_number = ? AND image_url IS NOT NULL",
                (r, i) -> r.getString(1), storyId, sceneNumber).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Resim bulunamadı"));
        return StoryImageService.imageFile(storage, key);
    }

    @Transactional(readOnly = true)
    public Page<ParentRow> parents(String query, int page) {
        int at = Math.clamp(page, 1, 100_000);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return Page.of(jdbc.query("""
                SELECT p.id, p.email, p.first_name || ' ' || p.last_name AS name, p.is_email_verified, p.is_active, p.created_at,
                       coalesce(w.story_credit_balance, 0) AS credits, coalesce(w.interactive_credit_balance, 0) AS interactive,
                       (SELECT count(*) FROM child_profiles c WHERE c.parent_id = p.id AND c.is_active) AS children,
                       (SELECT count(*) FROM stories s WHERE s.parent_id = p.id) AS stories,
                       (SELECT string_agg(x.name || ' × ' || x.n, ', ' ORDER BY x.name) FROM
                           (SELECT i.name, sum(i.quantity) AS n FROM payment_orders o JOIN payment_order_items i ON i.order_id = o.id
                            WHERE o.parent_id = p.id AND o.status = 'PAID' GROUP BY i.name) x) AS packages
                FROM parents p LEFT JOIN credit_wallets w ON w.parent_id = p.id
                WHERE ? = '' OR lower(p.email) LIKE '%' || ? || '%' OR lower(p.first_name || ' ' || p.last_name) LIKE '%' || ? || '%'
                ORDER BY p.created_at DESC, p.id DESC LIMIT ? OFFSET ?""",
                (r, i) -> new ParentRow(r.getLong("id"), r.getString("email"), r.getString("name"), r.getBoolean("is_email_verified"),
                        r.getBoolean("is_active"), r.getInt("credits"), r.getInt("interactive"), r.getLong("children"), r.getLong("stories"),
                        r.getString("packages"), instant(r.getTimestamp("created_at"))),
                q, q, q, PAGE_SIZE + 1, (at - 1) * PAGE_SIZE), at);
    }

    /** V30: ebeveynin yazdığı masal metni (yoksa null). */
    @Transactional(readOnly = true)
    public String customStory(long storyId) {
        return jdbc.query("SELECT custom_story FROM stories WHERE id = ?", (rs, i) -> rs.getString(1), storyId)
                .stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    public record CustomStoryRejection(java.time.LocalDateTime at, String category, String reason) {}

    /** V30: reddedilen kendi masalı denemeleri (metin saklanmaz). */
    @Transactional(readOnly = true)
    public List<CustomStoryRejection> customStoryRejections(long parentId, int limit) {
        return jdbc.query("""
                SELECT created_at, category, reason FROM custom_story_rejections WHERE parent_id = ? ORDER BY created_at DESC LIMIT ?""",
                (rs, i) -> new CustomStoryRejection(rs.getTimestamp(1).toInstant().atZone(ISTANBUL).toLocalDateTime(),
                        rs.getString(2), rs.getString(3)), parentId, limit);
    }

    // ---------- Değişiklikler (hepsi denetim kaydı bırakır) ----------

    @Transactional
    public void moderate(long adminId, long storyId, StoryModerationReview.Decision decision, String reason, String ip) {
        moderate(adminId, storyId, decision, reason, null, ip);
    }

    /** seen: yöneticinin sayfada gördüğü içeriğin özeti; bu arada başlık ya da resimler değiştiyse onay kabul edilmez. */
    @Transactional
    public void moderate(long adminId, long storyId, StoryModerationReview.Decision decision, String reason, String seen, String ip) {
        Story story = stories.lock(storyId).orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
        if (decision == StoryModerationReview.Decision.APPROVED) {
            if (pendingImages(storyId) > 0) {
                throw new ConflictException("Sahne resimleri hâlâ çiziliyor. Resimler tamamlanınca inceleyip onaylayabilirsiniz.");
            }
            if (seen != null && !seen.equals(review(storyId).stamp())) {
                throw new ConflictException("Bu sayfayı açtıktan sonra masalın başlığı ya da resimleri değişti. Yeni hâlini inceleyip yeniden karar verin.");
            }
        }
        story.setModerationStatus(decision == StoryModerationReview.Decision.APPROVED
                ? StoryEnums.ModerationStatus.APPROVED : StoryEnums.ModerationStatus.REJECTED);
        // Paylaşma isteği olan masal onaylanınca Reels'te yayına girer; reddedilince yayından kalkar
        boolean shared = story.getVisibility() == StoryEnums.Visibility.PUBLIC
                && story.getStatus() == StoryEnums.Status.COMPLETED && story.getSavedAt() != null;
        if (decision == StoryModerationReview.Decision.APPROVED && shared) {
            if (story.getPublishedAt() == null) {
                story.setPublishedAt(java.time.Instant.now());
            }
            audio.enqueueForReels(story); // Keşfet'te dinlenecek ses (kişiselleştirilmişse adı "Minik" okunur)
        } else {
            story.setPublishedAt(null);
        }
        StoryModerationReview review = new StoryModerationReview();
        review.setStory(story);
        review.setAdmin(admins.getReferenceById(adminId));
        review.setDecision(decision);
        review.setReviewSource(StoryModerationReview.Source.ADMIN);
        review.setReason(blankToNull(reason));
        reviews.save(review);
        audit.record(adminId, decision == StoryModerationReview.Decision.APPROVED ? "STORY_APPROVED" : "STORY_REJECTED",
                "story", storyId, blankToNull(reason), ip);
    }

    @Transactional
    public void setParentActive(long adminId, long parentId, boolean active, String ip) {
        Parent parent = parents.findById(parentId).orElseThrow(() -> new NotFoundException("Ebeveyn bulunamadı"));
        parent.setActive(active);
        audit.record(adminId, active ? "PARENT_ACTIVATED" : "PARENT_SUSPENDED", "parent", parentId, parent.getEmail(), ip);
    }

    @Transactional
    public void grantCredits(long adminId, long parentId, int amount, String ip) {
        if (amount < 1 || amount > MAX_CREDIT_GRANT) {
            throw new FieldValidationException("amount", "1 ile " + MAX_CREDIT_GRANT + " arasında bir kredi girin");
        }
        billing.grantStoryCredits(parentId, amount, "Yönetici tarafından eklendi");
        audit.record(adminId, "PARENT_CREDITS", "parent", parentId, "+" + amount + " masal kredisi", ip);
    }

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n == null ? 0 : n;
    }

    /** Panelde saatler İstanbul saatiyle gösterilir. */
    static LocalDateTime instant(Timestamp t) {
        return t == null ? null : LocalDateTime.ofInstant(t.toInstant(), ISTANBUL);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

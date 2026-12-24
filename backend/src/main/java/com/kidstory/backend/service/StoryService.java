package com.kidstory.backend.service;

import com.kidstory.backend.dto.StoryDetailResponse;
import com.kidstory.backend.dto.StoryRequest;
import com.kidstory.backend.dto.StorySummaryResponse;
import com.kidstory.backend.entity.CharacterBible;
import com.kidstory.backend.entity.ChildProfile;
import com.kidstory.backend.entity.GenerationJob;
import com.kidstory.backend.entity.LocationBible;
import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.entity.Story;
import com.kidstory.backend.entity.StoryCharacter;
import com.kidstory.backend.entity.StoryEnums;
import com.kidstory.backend.entity.StoryScene;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.EmailNotVerifiedException;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.CharacterBibleRepository;
import com.kidstory.backend.repository.ChildProfileRepository;
import com.kidstory.backend.repository.GenerationJobRepository;
import com.kidstory.backend.repository.LocationBibleRepository;
import com.kidstory.backend.repository.ParentRepository;
import com.kidstory.backend.repository.StoryCharacterRepository;
import com.kidstory.backend.repository.StoryRepository;
import com.kidstory.backend.repository.StorySceneRepository;
import com.kidstory.backend.security.SecureTokens;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Masal isteği, kütüphane ve masal görüntüleme. parentId her zaman oturumdan/token'dan gelir. */
@Service
@RequiredArgsConstructor
public class StoryService {

    private final StoryRepository stories;
    private final StorySceneRepository scenes;
    private final StoryCharacterRepository storyCharacters;
    private final GenerationJobRepository jobs;
    private final ParentRepository parents;
    private final ChildProfileRepository children;
    private final CharacterBibleRepository characters;
    private final LocationBibleRepository locations;
    private final BillingService billing;
    private final StoryAudioService audio;
    private final StoryImageService images;
    private final ContentFilterService contentFilter;
    private final MediaStorage storage;
    private final SaveQuotaService saveQuota;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final CustomStoryGuard customGuard;
    private final org.springframework.transaction.PlatformTransactionManager transactions;

    /** Başlık en fazla bu kadar karakter olabilir (ebeveyn düzenlemesi). */
    static final int MAX_TITLE = 160;

    /**
     * Krediyi harcar, masalı ve metin üretim işini kuyruğa koyar. Üretim arka planda yapılır.
     * Ebeveyn kendi masalını yazdıysa metin önce, işlem dışında sıkı denetimden geçer (yapay zekâ incelemesi sürebilir).
     */
    public StorySummaryResponse request(Long parentId, StoryRequest r) {
        if (!parents.findById(parentId).orElseThrow().isEmailVerified()) {
            throw new EmailNotVerifiedException();
        }
        // Aynı istek yeniden geldiyse (çift dokunma, kopan bağlantı) ilk masal döner; metin yeniden incelenmez
        String key = requestKey(r);
        if (key != null) {
            java.util.Optional<Story> first = stories.findByParentIdAndRequestKey(parentId, key);
            if (first.isPresent()) {
                return StorySummaryResponse.from(first.get());
            }
        }
        billing.requireStoryCredit(parentId); // kredi yoksa metin boşuna incelenmez; kesin denetim harcama sırasındadır
        String custom = null;
        if (r.customStory() != null && !r.customStory().isBlank()) {
            String childName = r.childId() == null ? null
                    : children.findByIdAndParentIdAndActiveTrue(r.childId(), parentId).map(ChildProfile::getName).orElse(null);
            custom = customGuard.check(parentId, r.customStory(), childName);
        }
        String reviewed = custom;
        try {
            return new org.springframework.transaction.support.TransactionTemplate(transactions).execute(s -> create(parentId, r, reviewed, key));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // İki istek aynı anda geldi: ikincisi geri alındı (kredi harcanmadı), ilkinin masalı döner
            return (key == null ? java.util.Optional.<Story>empty() : stories.findByParentIdAndRequestKey(parentId, key))
                    .map(StorySummaryResponse::from).orElseThrow(() -> e);
        }
    }

    /**
     * Sihirbazın gönderim anahtarı ile seçimlerin özeti. Ebeveyn geri dönüp seçimini değiştirirse özet de değişir ve yeni masal açılır.
     */
    private static String requestKey(StoryRequest r) {
        if (r.requestId() == null || r.requestId().isBlank()) {
            return null;
        }
        return SecureTokens.hash(String.join("\u0000", r.requestId().strip(), String.valueOf(r.childId()), String.valueOf(r.primaryCharacterId()),
                String.valueOf(r.sideCharacterIds()), String.valueOf(r.locationId()), String.valueOf(r.theme()),
                String.valueOf(r.narrationStyle()), String.valueOf(r.length()), String.valueOf(r.includeChild()),
                String.valueOf(r.customStory())));
    }

    private StorySummaryResponse create(Long parentId, StoryRequest r, String customStory, String requestKey) {
        Parent parent = parents.findById(parentId).orElseThrow();
        if (!parent.isEmailVerified()) {
            throw new EmailNotVerifiedException();
        }
        ChildProfile child = children.findByIdAndParentIdAndActiveTrue(r.childId(), parentId)
                .orElseThrow(() -> new FieldValidationException("childId", "Çocuk profili bulunamadı"));
        CharacterBible primary = usableCharacter(r.primaryCharacterId(), "primaryCharacterId");
        Set<Long> sideIds = new LinkedHashSet<>(r.sideCharacterIds() == null ? List.of() : r.sideCharacterIds());
        sideIds.remove(primary.getId());
        if (sideIds.size() > 2) {
            throw new FieldValidationException("sideCharacterIds", "En fazla 2 yan karakter seçebilirsiniz");
        }
        List<CharacterBible> sides = sideIds.stream().map(id -> usableCharacter(id, "sideCharacterIds")).toList();
        LocationBible location = (r.locationId() == null ? java.util.Optional.<LocationBible>empty()
                : locations.findByIdAndSystemPresetTrueAndActiveTrue(r.locationId()))
                .orElseThrow(() -> new FieldValidationException("locationId", "Mekân bulunamadı"));

        Story story = new Story();
        story.setParent(parent);
        story.setChild(child);
        story.setChildName(child.getName());
        story.setRequestKey(requestKey);
        story.setPrimaryCharacter(primary);
        story.setPrimaryLocation(location);
        story.setTitle("Yeni masal");
        story.setTheme(r.theme());
        story.setNarrationStyle(r.narrationStyle());
        story.setTotalScenes(r.length().scenes());
        story.setTargetDurationMinutes(r.length().minutes());
        story.setPersonalizedUsed(r.includeChild());
        story.setCustomStory(customStory);
        stories.saveAndFlush(story);

        for (CharacterBible side : sides) {
            StoryCharacter link = new StoryCharacter();
            link.setStory(story);
            link.setCharacter(side);
            storyCharacters.save(link);
        }

        billing.spendStoryCredit(parentId, story);

        GenerationJob job = new GenerationJob();
        job.setStory(story);
        job.setJobType(GenerationJob.Type.STORY_TEXT);
        jobs.save(job);
        return StorySummaryResponse.from(story);
    }

    public static final int PAGE_SIZE = 20;

    /** Kaydedilmiş masal sayıları (liste sayfalı geldiği için ayrıca verilir). */
    public record Counts(long saved, long favorites) {
    }

    @Transactional(readOnly = true)
    public Counts counts(Long parentId) {
        return jdbc.queryForObject("""
                        SELECT count(*) AS saved, count(f.story_id) AS favorites
                        FROM stories s LEFT JOIN story_favorites f ON f.story_id = s.id AND f.parent_id = s.parent_id
                        WHERE s.parent_id = ? AND s.saved_at IS NOT NULL""",
                (rs, i) -> new Counts(rs.getLong("saved"), rs.getLong("favorites")), parentId);
    }

    /** Kaydedilmiş masallar, en yeni başta; page 0'dan başlar. childId null ise bütün çocuklar. */
    @Transactional(readOnly = true)
    public List<StorySummaryResponse> list(Long parentId, Long childId, boolean onlyFavorites, int page, int size) {
        Pageable window = PageRequest.of(Math.max(0, page), size);
        List<Story> found = childId != null
                ? stories.findByParentIdAndChildIdAndSavedAtIsNotNullOrderByCreatedAtDescIdDesc(parentId, childId, window)
                : onlyFavorites ? stories.favorites(parentId, window)
                : stories.findByParentIdAndSavedAtIsNotNullOrderByCreatedAtDescIdDesc(parentId, window);
        if (found.isEmpty()) {
            return List.of();
        }
        Set<Long> withAudio = new HashSet<>(scenes.findStoryIdsWithFullAudio(found.stream().map(Story::getId).toList()));
        Set<Long> favorites = favoriteIds(parentId);
        return found.stream()
                .map(s -> StorySummaryResponse.from(s, withAudio.contains(s.getId()), favorites.contains(s.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public StoryDetailResponse get(Long parentId, Long storyId) {
        Story story = owned(parentId, storyId);
        List<StoryScene> sceneList = scenes.findByStoryIdOrderBySceneNumberAsc(storyId);
        List<StoryDetailResponse.Scene> list = sceneList.stream()
                .map(s -> new StoryDetailResponse.Scene(s.getSceneNumber(), s.getSceneText(),
                        s.getImageUrl() == null ? null : "/api/v1/stories/" + storyId + "/scenes/" + s.getSceneNumber() + "/image",
                        s.getAudioUrl() == null ? null : "/api/v1/stories/" + storyId + "/scenes/" + s.getSceneNumber() + "/audio",
                        s.getAudioDurationSeconds()))
                .toList();
        StoryDetailResponse.Progress audioStatus = audio.status(storyId, sceneList);
        return new StoryDetailResponse(
                StorySummaryResponse.from(story, "READY".equals(audioStatus.status()), favoriteIds(parentId).contains(storyId)),
                StoryCatalog.style(story.getNarrationStyle()), list, audioStatus, images.status(storyId, sceneList), recipe(story));
    }

    /** "Son üretilen": süresi dolmamış en yeni geçici masal (childId null ise bütün çocuklar için). */
    @Transactional(readOnly = true)
    public java.util.Optional<StorySummaryResponse> latestUnsaved(Long parentId, Long childId) {
        java.util.Optional<Story> story = childId == null
                ? stories.findFirstByParentIdAndSavedAtIsNullAndCreatedAtAfterOrderByCreatedAtDesc(parentId, StoryRetention.cutoff())
                : stories.findFirstByParentIdAndChildIdAndSavedAtIsNullAndCreatedAtAfterOrderByCreatedAtDesc(parentId, childId, StoryRetention.cutoff());
        return story.filter(s -> s.getStatus() != StoryEnums.Status.FAILED).map(StorySummaryResponse::from);
    }

    /**
     * "Bu masalı kaydet": kota denetimi (sunucuda), isteğe bağlı başlık düzeltmesi ve kaydetme.
     * Yalnızca hazırlanmış (COMPLETED) ve süresi dolmamış geçici masal kaydedilir; zaten kayıtlıysa yalnızca başlık güncellenir.
     */
    @Transactional
    public StorySummaryResponse save(Long parentId, Long storyId, String title) {
        Story story = owned(parentId, storyId);
        if (story.getStatus() != StoryEnums.Status.COMPLETED) {
            throw new ConflictException("Masal henüz hazır değil; hazır olunca kaydedebilirsiniz.");
        }
        if (title != null && !title.isBlank()) {
            changeTitle(story, title);
        }
        if (story.getSavedAt() == null) {
            saveQuota.ensureCanSave(parentId);
            story.setSavedAt(java.time.Instant.now());
        }
        return StorySummaryResponse.from(story);
    }

    /** "Kaydetme": geçici masal ve dosyaları silinir (kayıtlı masal bu yolla silinemez). Kredi iade edilmez (karar). */
    @Transactional
    public Long discard(Long parentId, Long storyId) {
        Story story = owned(parentId, storyId);
        if (story.getSavedAt() != null) {
            throw new ConflictException("Kaydedilmiş masal bu işlemle silinemez.");
        }
        Long childId = story.getChild() == null ? null : story.getChild().getId();
        stories.delete(story);
        deleteFilesAfterCommit(storyId);
        return childId;
    }

    /**
     * "Masalı sil": kaydedilmiş ya da geçici masalı dosyalarıyla kalıcı olarak siler; paylaşılıyorsa Keşfet'ten kalkar.
     * Kredi iade edilmez. Hazırlanmakta olan masal silinemez (sonucu beklenir; başarısız olursa kredisi iade edilir).
     */
    @Transactional
    public Long delete(Long parentId, Long storyId) {
        Story story = owned(parentId, storyId);
        if (story.getStatus() == StoryEnums.Status.PENDING || story.getStatus() == StoryEnums.Status.GENERATING) {
            throw new ConflictException("Masal hazırlanıyor; hazır olunca silebilirsiniz.");
        }
        Long childId = story.getChild() == null ? null : story.getChild().getId();
        stories.delete(story);
        deleteFilesAfterCommit(storyId);
        return childId;
    }

    /** Favorilere ekler ya da çıkarır. Yalnızca kaydedilmiş masal favori olabilir (geçici masal 24 saatte silinir). */
    @Transactional
    public StorySummaryResponse favorite(Long parentId, Long storyId, boolean on) {
        Story story = owned(parentId, storyId);
        if (on) {
            if (story.getSavedAt() == null) {
                throw new ConflictException("Favorilere eklemek için önce masalı kaydedin.");
            }
            jdbc.update("INSERT INTO story_favorites (parent_id, story_id) VALUES (?, ?) ON CONFLICT (parent_id, story_id) DO NOTHING",
                    parentId, storyId);
        } else {
            jdbc.update("DELETE FROM story_favorites WHERE parent_id = ? AND story_id = ?", parentId, storyId);
        }
        return StorySummaryResponse.from(story, false, on);
    }

    /**
     * Reels'te paylaşma isteği: masal yönetici onayına düşer, onaylanınca akışta görünür.
     * Yalnızca kaydedilmiş ve hazır masal paylaşılabilir. Reddedilmiş masal yeniden gönderilemez.
     * showRealName: çocuğun adı gizlenmesin; false ise Keşfet'te metinde ve seste "Minik" olarak geçer.
     */
    @Transactional
    public StorySummaryResponse share(Long parentId, Long storyId, boolean showRealName) {
        Story story = owned(parentId, storyId);
        if (story.getSavedAt() == null || story.getStatus() != StoryEnums.Status.COMPLETED) {
            throw new ConflictException("Paylaşmak için önce masalı kaydedin.");
        }
        if (story.getVisibility() == StoryEnums.Visibility.PUBLIC) {
            return StorySummaryResponse.from(story, false, favoriteIds(parentId).contains(storyId));
        }
        if (story.getModerationStatus() == StoryEnums.ModerationStatus.REJECTED) {
            throw new ConflictException("Bu masal paylaşıma uygun bulunmadı.");
        }
        story.setVisibility(StoryEnums.Visibility.PUBLIC);
        story.setShareRealName(showRealName && story.isPersonalizedUsed());
        story.setModerationStatus(StoryEnums.ModerationStatus.PENDING); // her paylaşım yeniden onaylanır
        return StorySummaryResponse.from(story, false, favoriteIds(parentId).contains(storyId));
    }

    /** Paylaşımı kaldırır: masal akıştan hemen çıkar; beğeniler silinir. */
    @Transactional
    public StorySummaryResponse unshare(Long parentId, Long storyId) {
        Story story = owned(parentId, storyId);
        story.setPublishedAt(null);
        story.setVisibility(StoryEnums.Visibility.PRIVATE);
        story.setShareRealName(false);
        reviewAgain(story); // yeniden paylaşım yeni onay ister
        boolean reported = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM story_reports WHERE story_id = ?)", Boolean.class, storyId));
        if (story.getModerationStatus() == StoryEnums.ModerationStatus.PENDING && !reported) {
            story.setModerationStatus(StoryEnums.ModerationStatus.NOT_REQUESTED); // onay kuyruğundan çıkar
        }
        jdbc.update("DELETE FROM story_likes WHERE story_id = ?", storyId);
        return StorySummaryResponse.from(story, false, favoriteIds(parentId).contains(storyId));
    }

    private Set<Long> favoriteIds(Long parentId) {
        return new HashSet<>(jdbc.queryForList("SELECT story_id FROM story_favorites WHERE parent_id = ?", Long.class, parentId));
    }

    private StoryDetailResponse.Recipe recipe(Story story) {
        List<Long> sides = storyCharacters.findByStoryIdOrderByIdAsc(story.getId()).stream()
                .map(link -> link.getCharacter().getId()).toList();
        String length = java.util.Arrays.stream(StoryEnums.Length.values())
                .filter(l -> l.scenes() == story.getTotalScenes()).map(Enum::name).findFirst().orElse(null);
        ChildProfile child = story.getChild();
        return new StoryDetailResponse.Recipe(child == null || !child.isActive() ? null : child.getId(),
                story.getPrimaryCharacter().getId(), sides, story.getPrimaryLocation().getId(),
                story.getTheme().name(), story.getNarrationStyle().name(), length, story.isPersonalizedUsed());
    }

    /** Ebeveyn başlığı sonradan düzenler (güvenlik denetiminden geçer). */
    @Transactional
    public void rename(Long parentId, Long storyId, String title) {
        changeTitle(owned(parentId, storyId), title);
    }

    /** Paylaşılan (onay bekleyen ya da yayındaki) masalın adı kilitlidir: onaylanan ad ile görünen ad hep aynı kalır. */
    private void changeTitle(Story story, String raw) {
        String title = validTitle(raw);
        if (title.equals(story.getTitle())) {
            return;
        }
        String share = StorySummaryResponse.shareStatus(story);
        if ("PENDING".equals(share) || "PUBLISHED".equals(share)) {
            throw new ConflictException("Paylaşılan masalın adı değiştirilemez. Önce paylaşımı kaldırın; sonra adı değiştirip yeniden paylaşabilirsiniz.");
        }
        story.setTitle(title);
        reviewAgain(story);
    }

    /** Onaydan sonra içeriği değişen masal yeniden onaylanmadan Keşfet'te görünmez. */
    static void reviewAgain(Story story) {
        if (story.getModerationStatus() == StoryEnums.ModerationStatus.APPROVED) {
            story.setPublishedAt(null);
            story.setModerationStatus(story.getVisibility() == StoryEnums.Visibility.PUBLIC
                    ? StoryEnums.ModerationStatus.PENDING : StoryEnums.ModerationStatus.NOT_REQUESTED);
        }
    }

    String validTitle(String raw) {
        String title = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
        if (title.isEmpty() || title.length() > MAX_TITLE) {
            throw new FieldValidationException("title", "Başlık 1-" + MAX_TITLE + " karakter olmalıdır");
        }
        contentFilter.findBlockedWord(title).ifPresent(w -> {
            throw new FieldValidationException("title", "Bu başlık masal kurallarına uymuyor; lütfen başka bir başlık yazın.");
        });
        return title;
    }

    /** Sahiplik ve geçici masalın süresi: süresi dolmuş geçici masal artık yokmuş gibi davranır. */
    private Story owned(Long parentId, Long storyId) {
        Story story = stories.findByIdAndParentId(storyId, parentId)
                .orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
        if (StoryRetention.expired(story)) {
            throw new NotFoundException("Bu masalın süresi doldu; kaydedilmediği için silindi.");
        }
        return story;
    }

    private void deleteFilesAfterCommit(Long storyId) {
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        storage.deleteFolder("stories/" + storyId);
                    }
                });
    }

    @Transactional(readOnly = true)
    public boolean emailVerified(Long parentId) {
        return parents.findById(parentId).map(Parent::isEmailVerified).orElse(false);
    }

    /** Yalnızca yöneticilerin tanımladığı, yayındaki karakterler seçilebilir (V10). */
    private CharacterBible usableCharacter(Long id, String field) {
        if (id == null) {
            throw new FieldValidationException(field, "Lütfen bir karakter seçin");
        }
        return characters.findByIdAndSystemPresetTrueAndActiveTrue(id)
                .orElseThrow(() -> new FieldValidationException(field, "Karakter bulunamadı"));
    }
}

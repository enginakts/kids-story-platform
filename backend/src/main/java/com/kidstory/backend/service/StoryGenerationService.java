package com.kidstory.backend.service;

import com.kidstory.backend.entity.AiProviderConfig;
import com.kidstory.backend.entity.CharacterBible;
import com.kidstory.backend.entity.GenerationJob;
import com.kidstory.backend.entity.PromptTemplate;
import com.kidstory.backend.entity.Story;
import com.kidstory.backend.entity.StoryCharacter;
import com.kidstory.backend.entity.StoryEnums;
import com.kidstory.backend.entity.StoryScene;
import com.kidstory.backend.repository.GenerationJobRepository;
import com.kidstory.backend.repository.PromptTemplateRepository;
import com.kidstory.backend.repository.StoryCharacterRepository;
import com.kidstory.backend.repository.StorySceneRepository;
import com.kidstory.backend.service.ai.AiRouter;
import com.kidstory.backend.service.ai.LlmClient;
import com.kidstory.backend.service.ai.LlmRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Masal üretim işinin adımları: 1) Trendyol LLM metni yazar, 2) Gemini sahnelere böler, 3) sahne resimleri ve sesleri kuyruğa girer.
 * Dış çağrılar veritabanı işlemi dışında yapılır; hazırlık ve sonuç kaydı kısa işlemlerdir.
 */
@Service
@RequiredArgsConstructor
public class StoryGenerationService {

    private static final Logger log = LoggerFactory.getLogger(StoryGenerationService.class);

    private final GenerationJobRepository jobs;
    private final StoryCharacterRepository storyCharacters;
    private final StorySceneRepository scenes;
    private final PromptTemplateRepository templates;
    private final StoryDraftParser parser;
    private final AiRouter router;
    private final BillingService billing;
    private final StoryAudioService audio;
    private final StoryImageService images;
    private final InterestGuard interests;
    private final com.kidstory.backend.repository.StoryRepository storyRepository;

    /**
     * textRequest hazırdır; sahne isteği 1. aşamanın metniyle kurulur (sceneRequest).
     */
    /** existingTitles/themeLabel/locationName/childName: başlık seçimi için (V17); çocuğun adı hiçbir LLM'e gitmez. */
    public record Prepared(Long jobId, LlmRequest textRequest, Function<StoryText, LlmRequest> sceneRequest,
                           boolean childAllowed, String placeholder, List<String> existingTitles, String themeLabel,
                           String locationName, String childName, boolean custom) {
    }

    /** title: sunucunun adaylar arasından seçtiği başlık (yer tutucu adlı hâli). */
    public record Generated(StoryDraft draft, String provider, String title) {
    }

    @Transactional
    public Prepared prepare(Long jobId) {
        GenerationJob job = jobs.findById(jobId).orElseThrow();
        Story story = job.getStory();
        story.setStatus(StoryEnums.Status.GENERATING);
        List<CharacterBible> sides = sides(story);
        PromptTemplate textTemplate = template(StoryPromptBuilder.TEXT_TEMPLATE);
        PromptTemplate sceneTemplate = template(StoryPromptBuilder.SCENE_TEMPLATE);
        LlmRequest textRequest = StoryPromptBuilder.text(textTemplate, story, sides, interests);
        // Sahne isteği için gereken alanlar işlem içinde okunur; fonksiyon işlem dışında güvenle çalışır.
        LlmRequest sceneProbe = StoryPromptBuilder.scenes(sceneTemplate, story, sides, new StoryText("\u0000T", "\u0000S"));
        Function<StoryText, LlmRequest> sceneRequest = text -> new LlmRequest(
                sceneProbe.systemPrompt(),
                sceneProbe.userPrompt().replace("\u0000T", text.title()).replace("\u0000S", text.body()),
                sceneProbe.schemaName(), sceneProbe.schema());
        return new Prepared(jobId, textRequest, sceneRequest, story.isPersonalizedUsed(), StoryPromptBuilder.placeholder(story, sides),
                storyRepository.otherTitles(story.getParent().getId(), story.getId()), StoryCatalog.theme(story.getTheme()),
                story.getPrimaryLocation().getName(), story.getChildName(), story.getCustomStory() != null);
    }

    /** İşlem dışında: iki aşamalı LLM çağrısı ve doğrulama. Hata fırlatırsa iş yeniden denenir. */
    public Generated generate(Prepared prepared) {
        AtomicReference<String> textProvider = new AtomicReference<>();
        // Dil denetimi çağrının içinde: Türkçe olmayan yanıt o sağlayıcının hatası sayılır, AiRouter sıradakine geçer;
        // hiçbiri Türkçe yazmazsa iş yeniden denenir. İngilizce masal ebeveyne ulaşmaz.
        String rawText = router.call(AiProviderConfig.Type.LLM, LlmClient.class, (client, config) -> {
            textProvider.set(config.getProviderName());
            String raw = client.complete(prepared.textRequest(), config);
            TurkishText.require(raw, "Masal metni");
            return raw;
        });
        StoryText candidates = parser.parseText(rawText, prepared.childAllowed(), prepared.placeholder());
        // Başlık: aynı çağrıdaki adaylardan, ebeveynin diğer başlıklarıyla çakışmayan ve içeriğe uygun olanı (ek çağrı yok)
        String title = StoryTitles.pick(candidates.titleCandidates(),
                t -> personalize(t, prepared, prepared.childName()), prepared.existingTitles(),
                prepared.themeLabel(), prepared.locationName());
        StoryText text = new StoryText(title, candidates.body(), candidates.titleCandidates());

        AtomicReference<String> sceneProvider = new AtomicReference<>();
        LlmRequest sceneRequest = prepared.sceneRequest().apply(text);
        // Sahne bölücü metni çevirmemeli: yalnızca sahne metinleri denetlenir (resim tarifleri bilerek İngilizcedir)
        StoryDraft draft = router.call(AiProviderConfig.Type.SCENE, LlmClient.class, (client, config) -> {
            sceneProvider.set(config.getProviderName());
            StoryDraft parsed = parser.parse(client.complete(sceneRequest, config), prepared.childAllowed(), prepared.placeholder());
            TurkishText.require(parsed.scenes().stream().map(StoryDraft.Scene::text).collect(Collectors.joining(" ")), "Sahne metni");
            return parsed;
        });
        if (prepared.custom()) {
            // Ebeveynin masalından üretilen metin de sıkı sözlükle denetlenir; takılırsa iş yeniden denenir
            java.util.stream.Stream.concat(java.util.stream.Stream.of(title), draft.scenes().stream().map(StoryDraft.Scene::text))
                    .map(CustomStoryGuard::strictWord).flatMap(java.util.Optional::stream).findFirst().ifPresent(word -> {
                        throw new com.kidstory.backend.exception.UnsafeContentException("Üretilen masalda uygun olmayan ifade: " + word);
                    });
        }
        return new Generated(draft, textProvider.get() + "+" + sceneProvider.get(), title);
    }

    @Transactional
    public void complete(Prepared prepared, Generated generated) {
        GenerationJob job = jobs.findById(prepared.jobId()).orElseThrow();
        Story story = job.getStory();
        if (job.getStatus() != GenerationJob.Status.RUNNING) {
            // Çok geç kalan sonuç: iş bu arada yarıda kalmış sayılıp yeniden sıraya girdi ya da kredisi iade edildi
            throw new IllegalStateException("İş artık bu işçide değil");
        }
        List<CharacterBible> sides = sides(story);
        // Masal boyunca tek ad: istek anındaki ad (profil arada değişse de masal ve gizleme aynı adı kullanır)
        String childName = story.getChildName();
        StoryDraft draft = generated.draft();

        // Sahne aşamasının (Gemini) başlığı değil, sunucunun seçtiği başlık kullanılır
        story.setTitle(personalize(generated.title(), prepared, childName));
        int number = 1;
        List<StoryScene> saved = new ArrayList<>();
        for (StoryDraft.Scene s : draft.scenes()) {
            String text = personalize(s.text().trim(), prepared, childName);
            StoryScene scene = new StoryScene();
            scene.setStory(story);
            scene.setLocation(story.getPrimaryLocation());
            scene.setSceneNumber(number++);
            scene.setSceneText(text);
            scene.setVoiceText(text);
            scene.setImagePrompt(StoryPromptBuilder.imagePrompt(s.imagePrompt(), story, sides, prepared.placeholder()));
            saved.add(scenes.save(scene));
        }
        story.setTotalScenes(draft.scenes().size());
        // Metin hazır olunca masal okunabilir; sahne resimleri (Adım 6) ve sesleri (Adım 7) arka planda hazırlanır.
        story.setStatus(StoryEnums.Status.COMPLETED);
        images.enqueue(story, saved);
        audio.enqueue(story, saved);

        job.setStatus(GenerationJob.Status.SUCCEEDED);
        job.setProviderName(generated.provider());
        job.setFinishedAt(Instant.now());
        job.setLastError(null);
    }

    /** Deneme hakkı varsa iş yeniden kuyruğa girer; yoksa masal başarısız olur ve kredi iade edilir. */
    @Transactional
    public void fail(Long jobId, Exception error) {
        GenerationJob job = jobs.findById(jobId).orElseThrow();
        Story story = job.getStory();
        if (job.getStatus() != GenerationJob.Status.RUNNING) {
            return; // başka işçi üstlendi ya da sonuçlandı; kredi iki kez iade edilmez
        }
        if (JobRetry.reschedule(job, error, 15)) {
            log.info("Masal üretimi yeniden denenecek (job={}, deneme={}): {}", jobId, job.getAttemptCount(), job.getLastError());
            return;
        }
        story.setStatus(StoryEnums.Status.FAILED);
        billing.refundStoryCredit(story.getParent().getId(), story);
        log.warn("Masal üretimi başarısız (job={}, story={}): {}", jobId, story.getId(), job.getLastError());
    }

    private PromptTemplate template(String key) {
        return templates.findByTemplateKeyAndActiveTrue(key).orElseThrow();
    }

    private List<CharacterBible> sides(Story story) {
        return storyCharacters.findByStoryIdOrderByIdAsc(story.getId()).stream().map(StoryCharacter::getCharacter).toList();
    }

    private static String personalize(String text, Prepared prepared, String childName) {
        return prepared.childAllowed() ? ChildNamePersonalizer.apply(text, prepared.placeholder(), childName) : text;
    }
}

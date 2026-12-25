package com.kidstory.backend;

import static com.kidstory.backend.entity.StoryModerationReview.Decision.APPROVED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.service.AdminService;
import com.kidstory.backend.service.StoryGenerationWorker;
import com.kidstory.backend.service.ai.LlmRequest;
import com.kidstory.backend.service.ai.RateLimitedException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Keşfet'te ad seçimi, başlık kilidi, resimli onay, masal ve çocuk silme, yinelenen istek ve sayfalama. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({EmbeddedPostgresConfig.class, ScriptedLlmClient.Config.class})
@ActiveProfiles("test")
@TestPropertySource(properties = "app.generation.worker-enabled=false")
class StorySharingTests {

    /** V12: sahne metni en az 25 kelime olmalı; test sahneleri bu güvenli dolguyla uzatılır (ilk cümle aynen kalır). */
    static final String FILLER = "Güneş ılık ılık parlıyordu ve çiçekler rüzgârla nazikçe sallanıyordu. Kuşlar dalların arasında neşeyle ötüyordu. "
            + "Herkes birbirine gülümsüyordu. Gün yumuşacık ve sakin geçiyordu, her yer huzur doluydu. Minik bir kelebek de çiçekten çiçeğe uçuyordu.";

    private static final String TEXT = """
            Kiko'nun Paylaşma Günü

            Kiko'ya bir sepet çilek geldi.

            Kiko'nun gülümsemesi parladı.

            Dostlar el ele tutuştu.

            Herkes huzurla uyudu.""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired @Qualifier("textLlm") ScriptedLlmClient text;
    @Autowired @Qualifier("sceneLlm") ScriptedLlmClient scenes;
    @Autowired StoryGenerationWorker worker;
    @Autowired com.kidstory.backend.service.UnsavedStoryCleaner cleaner;
    @Autowired com.kidstory.backend.service.MediaStorage storage;

    private String token;
    private String email;
    private long childId;
    private long presetId;
    private long locationId;

    @Autowired AdminService admin;
    @Autowired com.kidstory.backend.service.OldRecordCleaner oldRecords;

    @BeforeEach
    void setUp() throws Exception {
        text.reset();
        scenes.reset();
        // Taslak sağlayıcılar devre dışı: gerçek sağlayıcı hatası sessizce taslağa düşmesin, yeniden deneme test edilsin.
        jdbc.update("UPDATE ai_providers_config SET is_active = FALSE WHERE provider_name LIKE 'stub%'");
        jdbc.update("UPDATE generation_jobs SET status = 'SUCCEEDED' WHERE status IN ('QUEUED', 'RUNNING')");
        email = UUID.randomUUID() + "@example.com";
        token = JsonPath.read(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"Parola123!","firstName":"Ayşe","lastName":"Kaya","consent":true}
                """.formatted(email))).andReturn().getResponse().getContentAsString(), "$.accessToken");
        jdbc.update("UPDATE parents SET is_email_verified = TRUE WHERE email = ?", email);
        childId = ((Number) JsonPath.read(mvc.perform(post("/api/v1/children").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Ada\",\"age\":5,\"favoriteAnimals\":\"Kedi\"}"))
                .andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        presetId = jdbc.queryForObject("SELECT min(id) FROM character_bibles WHERE is_system_preset", Long.class);
        locationId = jdbc.queryForObject("SELECT min(id) FROM location_bibles", Long.class);
    }

    /** Çocuğun adı profil sonradan değişse de gizli kalır; hesap silinince de eski ad yayında kalmaz. */
    @Test
    void hiddenNameStaysHiddenAfterChildIsRenamedAndAccountDeleted() throws Exception {
        long storyId = published(false);
        jdbc.update("UPDATE stories SET custom_story = 'Ada ormana gider' WHERE id = ?", storyId);
        mvc.perform(api(put("/api/v1/children/" + childId).content("{\"name\":\"Bora\",\"age\":5}"), token)).andExpect(status().isOk());
        assertThat(reel(storyId)).contains("Minik").doesNotContain("Ada'").doesNotContain("Bora");

        mvc.perform(api(post("/api/v1/account/delete").content("{\"confirmWord\":\"SİL\",\"password\":\"Parola123!\"}"), token))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT title FROM stories WHERE id = ?", String.class, storyId)).isEqualTo("Minik'in Paylaşma Günü");
        assertThat(jdbc.queryForMap("SELECT child_name, custom_story, published_at IS NOT NULL AS published FROM stories WHERE id = ?", storyId))
                .containsEntry("child_name", null).containsEntry("custom_story", null).containsEntry("published", true);
        assertThat(jdbc.queryForList("SELECT scene_text || voice_text FROM story_scenes WHERE story_id = ?", String.class, storyId))
                .noneMatch(t -> t.contains("Ada'"));
        // Sahipsiz masal da bildirilebilir ve incelemeye düşer
        mvc.perform(api(post("/api/v1/stories/" + storyId + "/report").content("{\"reason\":\"SCARY\"}"), register()))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT published_at IS NULL FROM stories WHERE id = ?", Boolean.class, storyId)).isTrue();
    }

    @Test
    void parentMayChooseToShareWithTheRealName() throws Exception {
        long storyId = published(true);
        assertThat(reel(storyId)).contains("Ada'nın Paylaşma Günü").contains("/reels/" + storyId + "/scenes/1/audio");
        // Adı "Minik" okunan ayrı ses gerekmez
        assertThat(jdbc.queryForObject("SELECT count(*) FROM generation_jobs WHERE story_id = ? AND job_type = 'REEL_AUDIO'", Integer.class, storyId)).isZero();
        // Hesap silinince gerçek ad da silinir
        mvc.perform(api(post("/api/v1/account/delete").content("{\"confirmWord\":\"SİL\",\"password\":\"Parola123!\"}"), token))
                .andExpect(status().isNoContent());
        token = register();
        assertThat(reel(storyId)).contains("Minik").doesNotContain("Ada'").doesNotContain("/reels/" + storyId + "/scenes/1/audio");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM generation_jobs WHERE story_id = ? AND job_type = 'REEL_AUDIO'", Integer.class, storyId)).isEqualTo(4);
    }

    @Test
    void titleIsLockedWhileSharedAndResharingNeedsNewApproval() throws Exception {
        long storyId = published(false);
        String title = "/api/v1/stories/" + storyId + "/title", share = "/api/v1/stories/" + storyId + "/share";
        mvc.perform(api(put(title).content("{\"title\":\"Ada ve Yıldızlar\"}"), token)).andExpect(status().isConflict());
        mvc.perform(api(post("/api/v1/stories/" + storyId + "/save").content("{\"title\":\"Ada ve Yıldızlar\"}"), token)).andExpect(status().isConflict());
        mvc.perform(api(delete(share), token)).andExpect(jsonPath("$.shareStatus").value("NONE"));
        mvc.perform(api(put(title).content("{\"title\":\"Ada ve Yıldızlar\"}"), token)).andExpect(status().isOk());
        mvc.perform(api(post(share), token)).andExpect(jsonPath("$.shareStatus").value("PENDING"));
        TestPlans.give(jdbc, token);
        mvc.perform(api(get("/api/v1/reels"), token)).andExpect(jsonPath("$[?(@.id == " + storyId + ")]").isEmpty());
        mvc.perform(api(put(title).content("{\"title\":\"Başka Ad\"}"), token)).andExpect(status().isConflict());
    }

    @Test
    void approvalWaitsForImagesAndNewImageNeedsNewApproval() throws Exception {
        long storyId = completed();
        mvc.perform(api(post("/api/v1/stories/" + storyId + "/save"), token));
        mvc.perform(api(post("/api/v1/stories/" + storyId + "/share"), token));
        assertThatThrownBy(() -> approve(storyId)).isInstanceOf(ConflictException.class).hasMessageContaining("çiziliyor");

        // 1. sahnenin resmi çizilemedi, diğerleri hazır
        jdbc.update("UPDATE generation_jobs SET status = 'FAILED' WHERE story_id = ? AND job_type = 'SCENE_IMAGE'", storyId);
        jdbc.update("UPDATE story_scenes SET image_url = 'stories/' || story_id || '/x.jpg' WHERE story_id = ? AND scene_number > 1", storyId);
        String seen = admin.review(storyId).stamp();
        approve(storyId);
        assertThat(jdbc.queryForObject("SELECT published_at IS NOT NULL FROM stories WHERE id = ?", Boolean.class, storyId)).isTrue();

        mvc.perform(api(post("/api/v1/stories/" + storyId + "/images"), token)).andExpect(status().isAccepted());
        jdbc.update("UPDATE generation_jobs SET status = 'SUCCEEDED' WHERE story_id = ? AND job_type <> 'SCENE_IMAGE'", storyId);
        jdbc.update("UPDATE ai_providers_config SET is_active = TRUE WHERE provider_type = 'IMAGE' AND provider_name = 'stub'");
        try {
            while (worker.runOnce()) { }
        } finally {
            jdbc.update("UPDATE ai_providers_config SET is_active = FALSE WHERE provider_type = 'IMAGE' AND provider_name = 'stub'");
        }
        assertThat(jdbc.queryForMap("SELECT published_at, moderation_status FROM stories WHERE id = ?", storyId))
                .containsEntry("published_at", null).containsEntry("moderation_status", "PENDING");
        // Eski sayfadan gelen karar yeni resmi onaylayamaz
        assertThatThrownBy(() -> admin.moderate(adminId(), storyId, APPROVED, null, seen, "127.0.0.1")).isInstanceOf(ConflictException.class);
        MockHttpSession s = AdminLogin.session(mvc, "testadmin", "TestAdmin123!");
        mvc.perform(get("/admin/stories/" + storyId).session(s)).andExpect(content().string(containsString("/admin/stories/" + storyId + "/scenes/1/image")))
                .andExpect(content().string(containsString("Ad gizli paylaşım")));
        mvc.perform(get("/admin/stories/" + storyId + "/scenes/1/image").session(s)).andExpect(status().isOk());
    }

    @Test
    void savedStoryIsDeletedWithFilesAndLeavesReels() throws Exception {
        long storyId = published(false);
        storage.store("stories/" + storyId + "/scene-1-x.png", new byte[] {1});
        int before = credits();
        mvc.perform(api(delete("/api/v1/stories/" + storyId), register())).andExpect(status().isNotFound());
        mvc.perform(api(delete("/api/v1/stories/" + storyId), token)).andExpect(status().isNoContent());
        mvc.perform(api(get("/api/v1/stories/" + storyId), token)).andExpect(status().isNotFound());
        TestPlans.give(jdbc, token);
        mvc.perform(api(get("/api/v1/reels"), token)).andExpect(jsonPath("$[?(@.id == " + storyId + ")]").isEmpty());
        assertThat(storage.load("stories/" + storyId + "/scene-1-x.png")).isEmpty();
        assertThat(credits()).isEqualTo(before);
        long running = id(request(true));
        mvc.perform(api(delete("/api/v1/stories/" + running), token)).andExpect(status().isConflict());
    }

    @Test
    void removingAChildDeletesTheProfileButKeepsSavedStories() throws Exception {
        long running = id(request(true));
        mvc.perform(api(delete("/api/v1/children/" + childId), token)).andExpect(status().isConflict());
        text.willReturn(TEXT);
        scenes.willReturn(story("Başlık", "Kiko'ya bir sepet çilek geldi.", "Kiko'nun gülümsemesi parladı."));
        worker.runOnce();
        mvc.perform(api(post("/api/v1/stories/" + running + "/save"), token)).andExpect(status().isOk());
        mvc.perform(api(delete("/api/v1/children/" + childId), token)).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM child_profiles WHERE id = ?", Integer.class, childId)).isZero();
        mvc.perform(api(get("/api/v1/stories"), token)).andExpect(jsonPath("$[0].id").value(running)).andExpect(jsonPath("$[0].childName").value("Ada"));
        mvc.perform(api(get("/api/v1/stories/" + running), token)).andExpect(jsonPath("$.recipe.childId").isEmpty());
        mvc.perform(api(get("/api/v1/account/export"), token)).andExpect(jsonPath("$.cocuklar.length()").value(0))
                .andExpect(jsonPath("$.kaldirilanCocuklarinMasallari[0].sahneler.length()").value(4));
        MockHttpSession web = new MockHttpSession();
        mvc.perform(post("/login").session(web).with(csrf()).param("username", email).param("password", "Parola123!"));
        mvc.perform(get("/app/stories").session(web)).andExpect(content().string(containsString("Ada için")));
        mvc.perform(get("/app/stories/" + running).session(web)).andExpect(status().isOk());
    }

    @Test
    void repeatedRequestReturnsTheFirstStoryAndSpendsOneCredit() throws Exception {
        String body = body(childId, presetId, true).replaceFirst("\\{", "{\"requestId\":\"abc-1\",");
        long first = id(mvc.perform(api(post("/api/v1/stories").content(body), token)).andExpect(status().isAccepted()));
        long again = id(mvc.perform(api(post("/api/v1/stories").content(body), token)).andExpect(status().isAccepted()));
        assertThat(again).isEqualTo(first);
        assertThat(credits()).isEqualTo(2);

        // Aynı anda gelen iki istek de tek masal açar
        String parallel = body.replace("abc-1", "abc-2");
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var tasks = java.util.Collections.nCopies(2, (java.util.concurrent.Callable<Long>) () ->
                    id(mvc.perform(api(post("/api/v1/stories").content(parallel), token)).andExpect(status().isAccepted())));
            var ids = new java.util.HashSet<Long>();
            for (var f : pool.invokeAll(tasks)) {
                ids.add(f.get());
            }
            assertThat(ids).hasSize(1).doesNotContain(first);
        }
        assertThat(credits()).isEqualTo(1);
        // Seçim değişince (geri dönüp yeniden gönderme) yeni masal açılır
        assertThat(id(mvc.perform(api(post("/api/v1/stories").content(body.replace("\"includeChild\":true", "\"includeChild\":false")), token)))).isNotEqualTo(first);
    }

    @Test
    void storiesArePagedByTwenty() throws Exception {
        jdbc.update("""
                INSERT INTO stories (child_id, parent_id, primary_character_id, primary_location_id, title, theme, status, saved_at, created_at)
                SELECT ?, p.id, ?, ?, 'Masal ' || n, 'SHARING', 'COMPLETED', now(), now() - n * interval '1 minute'
                FROM parents p, generate_series(1, 25) n WHERE p.email = ?""", childId, presetId, locationId, email);
        jdbc.update("INSERT INTO story_favorites (parent_id, story_id) SELECT parent_id, id FROM stories WHERE child_id = ? AND title = 'Masal 25'", childId);
        mvc.perform(api(get("/api/v1/stories"), token)).andExpect(jsonPath("$.length()").value(20)).andExpect(jsonPath("$[0].title").value("Masal 1"));
        mvc.perform(api(get("/api/v1/stories").param("page", "1"), token)).andExpect(jsonPath("$.length()").value(5)).andExpect(jsonPath("$[4].title").value("Masal 25"));
        mvc.perform(api(get("/api/v1/stories").param("favorites", "true"), token)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(api(get("/api/v1/stories/counts"), token)).andExpect(jsonPath("$.saved").value(25)).andExpect(jsonPath("$.favorites").value(1));
        MockHttpSession web = new MockHttpSession();
        mvc.perform(post("/login").session(web).with(csrf()).param("username", email).param("password", "Parola123!"));
        mvc.perform(get("/app/stories").session(web)).andExpect(content().string(containsString("Daha fazla masal göster")))
                .andExpect(content().string(containsString("25 masal"))).andExpect(content().string(not(containsString("Masal 25<"))));
        mvc.perform(get("/app/stories").param("sayfa", "2").session(web)).andExpect(content().string(containsString("Masal 25<")))
                .andExpect(content().string(not(containsString("Daha fazla masal göster"))));
        mvc.perform(get("/app/children/" + childId).session(web)).andExpect(content().string(containsString("Daha fazla masal göster")));
    }

    /** Keşfet yalnızca paket alanlara açık: akış, resim, ses ve beğeni kapalıdır; iade edilen paket erişimi kapatır. */
    @Test
    void discoverIsOnlyForFamiliesWithAPackage() throws Exception {
        long storyId = published(true);
        String story = "/api/v1/reels/" + storyId;
        for (String path : new String[] {"/api/v1/reels", story + "/scenes/1/image", story + "/scenes/1/audio"}) {
            mvc.perform(api(get(path), token)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PLAN_REQUIRED"));
        }
        mvc.perform(api(put(story + "/like"), token)).andExpect(status().isConflict());
        // Kendi masalı ve paylaşımı etkilenmez
        mvc.perform(api(get("/api/v1/stories/" + storyId), token)).andExpect(status().isOk()).andExpect(jsonPath("$.story.shareStatus").value("PUBLISHED"));

        TestPlans.give(jdbc, token);
        mvc.perform(api(get("/api/v1/reels"), token)).andExpect(status().isOk());
        mvc.perform(api(put(story + "/like"), token)).andExpect(status().isOk());
        jdbc.update("UPDATE payment_orders SET status = 'REFUNDED', refunded_at = now() WHERE parent_id = (SELECT id FROM parents WHERE email = ?)", email);
        mvc.perform(api(get("/api/v1/reels"), token)).andExpect(status().isConflict());
    }

    /** Ücretsiz plan: 2 çocuk, 3 kredi. Paket alınınca sınır plan süresince artar; sınırda web krediler sayfasına gider. */
    @Test
    void planLimitsChildrenAndCreditsAndLeadsToCreditsPage() throws Exception {
        String child = "{\"name\":\"Can\",\"age\":5}";
        mvc.perform(api(post("/api/v1/children").content(child), token)).andExpect(status().isCreated());
        mvc.perform(api(post("/api/v1/children").content(child), token)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT")).andExpect(jsonPath("$.detail", containsString("en çok 2")));
        MockHttpSession web = new MockHttpSession();
        mvc.perform(post("/login").session(web).with(csrf()).param("username", email).param("password", "Parola123!"));
        mvc.perform(get("/app/children").session(web)).andExpect(content().string(containsString("/app/credits?cocuk")));
        mvc.perform(post("/app/children").session(web).with(csrf()).param("name", "Efe").param("age", "4"))
                .andExpect(redirectedUrl("/app/credits")).andExpect(flash().attributeExists("problem"));

        jdbc.update("""
                INSERT INTO payment_orders (order_no, parent_id, channel, status, amount_kurus, currency, provider_payment_id, paid_at, valid_until)
                SELECT 'T-' || id, id, 'IYZICO', 'PAID', 25500, 'TRY', 'pay-' || id, now(), now() + interval '6 months' FROM parents WHERE email = ?""", email);
        jdbc.update("""
                INSERT INTO payment_order_items (order_id, package_id, name, story_credits, unit_price_kurus)
                SELECT o.id, c.id, c.name, 30, 25500 FROM payment_orders o JOIN parents p ON p.id = o.parent_id, credit_packages c
                WHERE p.email = ? AND c.code = 'ECONOMY'""", email);
        for (int i = 0; i < 3; i++) {
            mvc.perform(api(post("/api/v1/children").content(child), token)).andExpect(status().isCreated());
        }
        mvc.perform(api(post("/api/v1/children").content(child), token)).andExpect(jsonPath("$.detail", containsString("en çok 5")));
        MockHttpSession s = AdminLogin.session(mvc, "testadmin", "TestAdmin123!");
        mvc.perform(get("/admin/parents").param("q", email).session(s)).andExpect(content().string(containsString("Ekonomik Paket × 1")));
        long parentId = jdbc.queryForObject("SELECT id FROM parents WHERE email = ?", Long.class, email);
        mvc.perform(get("/admin/parents/" + parentId).session(s)).andExpect(content().string(containsString("Satın alınan paketler")))
                .andExpect(content().string(containsString("255 TL")));

        jdbc.update("UPDATE credit_wallets SET story_credit_balance = 0 WHERE parent_id = ?", parentId);
        request(true).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NO_CREDITS"));
        mvc.perform(get("/app/stories/new").session(web)).andExpect(redirectedUrl("/app/credits"));
        mvc.perform(get("/app/credits").session(web)).andExpect(content().string(containsString("Planınızda en çok 5"))).andExpect(status().isOk());
    }

    /** Yarıda kalan iş yeniden denenir; deneme hakkı bittiyse masal başarısız olur ve kredi bir kez iade edilir. */
    @Test
    void stuckJobIsRetriedOnlyUpToTheLimit() throws Exception {
        long storyId = id(request(true));
        String stick = "UPDATE generation_jobs SET status = 'RUNNING', started_at = now() - interval '11 minutes', attempt_count = %s WHERE story_id = ?";
        jdbc.update(stick.formatted("1"), storyId);
        worker.runOnce();
        assertThat(jdbc.queryForObject("SELECT status FROM generation_jobs WHERE story_id = ?", String.class, storyId)).isEqualTo("QUEUED");
        jdbc.update(stick.formatted("max_attempts"), storyId);
        worker.runOnce();
        worker.runOnce();
        assertThat(jdbc.queryForObject("SELECT status FROM stories WHERE id = ?", String.class, storyId)).isEqualTo("FAILED");
        assertThat(credits()).isEqualTo(3);
    }

    @Test
    void pollRunsJobsInBackground() throws Exception {
        long storyId = id(request(true));
        text.willReturn(TEXT);
        scenes.willReturn(story("Başlık", "Kiko'ya bir sepet çilek geldi.", "Kiko'nun gülümsemesi parladı."));
        org.springframework.test.util.ReflectionTestUtils.setField(worker, "enabled", true);
        try {
            worker.poll();
            for (int i = 0; i < 100 && !"COMPLETED".equals(jdbc.queryForObject("SELECT status FROM stories WHERE id = ?", String.class, storyId)); i++) {
                Thread.sleep(100);
            }
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(worker, "enabled", false);
        }
        assertThat(jdbc.queryForObject("SELECT status FROM stories WHERE id = ?", String.class, storyId)).isEqualTo("COMPLETED");
    }

    @Test
    void oldRecordsAreCleaned() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        long parentId = jdbc.queryForObject("SELECT id FROM parents WHERE email = ?", Long.class, email);
        jdbc.update("UPDATE refresh_tokens SET expires_at = now() - interval '31 days' WHERE parent_id = ?", parentId);
        oldRecords.runOnce();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE parent_id = ?", Integer.class, parentId)).isZero();
        // Yabancı anahtar sütunlarının dizini eksik kalmasın (silme işlemleri bütün tabloyu taramasın)
        assertThat(jdbc.queryForList("""
                SELECT c.conrelid::regclass || '.' || a.attname FROM pg_constraint c
                JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = c.conkey[1]
                WHERE c.contype = 'f' AND NOT EXISTS (SELECT 1 FROM pg_index i WHERE i.indrelid = c.conrelid AND i.indkey[0] = c.conkey[1])
                ORDER BY 1""", String.class)).isEmpty();
    }

    private long published(boolean realName) throws Exception {
        long storyId = completed();
        mvc.perform(api(post("/api/v1/stories/" + storyId + "/save"), token)).andExpect(status().isOk());
        mvc.perform(api(post("/api/v1/stories/" + storyId + "/share").content("{\"showRealName\":" + realName + "}"), token))
                .andExpect(jsonPath("$.shareStatus").value("PENDING")).andExpect(jsonPath("$.shareRealName").value(realName));
        jdbc.update("UPDATE generation_jobs SET status = 'SUCCEEDED' WHERE story_id = ?", storyId);
        jdbc.update("UPDATE story_scenes SET audio_url = 'stories/' || story_id || '/a.mp3' WHERE story_id = ?", storyId);
        approve(storyId);
        return storyId;
    }

    private void approve(long storyId) {
        admin.moderate(adminId(), storyId, APPROVED, null, "127.0.0.1");
    }

    private long adminId() {
        return jdbc.queryForObject("SELECT id FROM admins WHERE username = 'testadmin'", Long.class);
    }

    private String reel(long storyId) throws Exception {
        TestPlans.give(jdbc, token);
        String all = mvc.perform(api(get("/api/v1/reels"), token)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString((Object) JsonPath.read(all, "$[?(@.id == " + storyId + ")]"));
    }

    private String register() throws Exception {
        return JsonPath.read(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s@example.com","password":"Parola123!","firstName":"B","lastName":"C","consent":true}
                """.formatted(UUID.randomUUID()))).andReturn().getResponse().getContentAsString(), "$.accessToken");
    }

    private long completed() throws Exception {
        long storyId = id(request(true));
        text.willReturn(TEXT);
        scenes.willReturn(story("Başlık", "Kiko'ya bir sepet çilek geldi.", "Kiko'nun gülümsemesi parladı."));
        worker.runOnce();
        return storyId;
    }

    private ResultActions request(boolean includeChild) throws Exception {
        return mvc.perform(post("/api/v1/stories").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(childId, presetId, includeChild)));
    }

    private long id(ResultActions actions) throws Exception {
        return ((Number) JsonPath.read(actions.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private int credits() {
        return jdbc.queryForObject("SELECT story_credit_balance FROM credit_wallets w JOIN parents p ON p.id = w.parent_id WHERE p.email = ?",
                Integer.class, email);
    }

    private static String story(String title, String first, String second) {
        return """
                {"title":"%s","scenes":[
                {"text":"%s","image_prompt":"Kiko waves at the stars"},
                {"text":"%s","image_prompt":"a bunny smiling"},
                {"text":"Dostlar el ele tutuştu.","image_prompt":"friends holding hands"},
                {"text":"Herkes huzurla uyudu.","image_prompt":"friends sleeping under the moon"}]}""".formatted(title, first, second)
                .replace(".\",\"image_prompt\"", ". " + FILLER + "\",\"image_prompt\"");
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private String body(long child, long character, boolean includeChild) {
        return """
                {"childId":%d,"primaryCharacterId":%d,"sideCharacterIds":[],"locationId":%d,"theme":"SHARING",
                 "narrationStyle":"WARM","length":"MEDIUM","includeChild":%s}""".formatted(child, character, locationId, includeChild);
    }
}

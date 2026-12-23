package com.kidstory.backend.config;

import com.kidstory.backend.service.MediaStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Yalnızca geliştirme ortamı: Keşfet (Reels) akışı boş görünmesin diye onaylı örnek masallar ekler.
 * Masallar sahipsizdir (parent_id/child_id boş; yayımlanmış masal için şemada izinli) ve kişiselleştirilmemiştir.
 * Sahne resimleri sitenin çizimlerinden medya klasörüne kopyalanır. Aynı başlıklı örnek varsa yeniden eklenmez.
 */
@Slf4j
@Profile("dev")
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
class DevReelsSeeder implements ApplicationRunner {

    private record Sample(String title, String hero, String location, String theme, String style, String[] images, String[] scenes) {}

    private static final List<Sample> SAMPLES = List.of(
            new Sample("Pamuk ve Paylaşılan Çilekler", "Pamuk", "Çiçekli Orman", "SHARING", "WARM",
                    new String[] {"tales/sepet-900.webp", "places/orman-800.webp", "tales/paylasma-900.webp", "tales/aile-900.webp"},
                    new String[] {
                            "Pamuk sabah erkenden uyandı ve mavi atkısını boynuna doladı. Annesi ona kocaman bir sepet verdi: \"Bugün çilek toplama günü!\"",
                            "Çiçekli Orman'ın kenarında kıpkırmızı çilekler parlıyordu. Pamuk sepetini ağzına kadar doldurdu ve mutlulukla kulaklarını salladı.",
                            "Dönüş yolunda bir sincap ve bir kirpi ona üzgün üzgün baktı; onlar hiç çilek bulamamıştı. Pamuk biraz düşündü, sonra sepetini uzattı: \"Gelin, birlikte yiyelim!\"",
                            "Akşam olduğunda üç arkadaş çimenlerin üstünde yan yana oturdu. Pamuk anladı ki paylaşılan çilekler, tek başına yenenlerden çok daha tatlıydı."}),
            new Sample("Leo'nun Cesur Adımı", "Leo", "Bulut Şatosu", "COURAGE", "BEDTIME",
                    new String[] {"places/bulut-800.webp", "tales/kapi-900.webp", "heroes/aslan.webp", "places/bulut-800.webp"},
                    new String[] {
                            "Leo, kırmızı papyonunu düzeltti ve gökyüzündeki Bulut Şatosu'na baktı. Şatoya çıkan merdiven pamuk gibi bulutlardan yapılmıştı.",
                            "Şatonun büyük kapısının önünde minik bir fare bekliyordu. \"Kapı çok ağır, açamıyorum\" dedi ince sesiyle.",
                            "Leo'nun kalbi biraz hızlı atıyordu ama derin bir nefes aldı. \"Birlikte deneyelim\" dedi ve kapıyı yavaşça itti; kapı gıcırdayarak açıldı.",
                            "İçeride yıldızlarla dolu bir oda vardı. Leo gülümsedi: cesaret, korkmamak değil, korksan da nazikçe bir adım atabilmekti."}),
            new Sample("Fikri ve Papatya Çayırı", "Fikri", "Çiçekli Orman", "NATURE_LOVE", "PLAYFUL",
                    new String[] {"tales/cayir-900.webp", "heroes/fil.webp", "places/orman-800.webp", "tales/cayir-900.webp"},
                    new String[] {
                            "Fikri papatya tacını takıp çayıra koştu. Rüzgâr çiçekleri sallıyor, arılar vızıl vızıl şarkı söylüyordu.",
                            "Bir papatyanın yaprakları susuzluktan aşağı sarkmıştı. Fikri hortumunu dereye daldırdı ve çiçeği usulca suladı.",
                            "Papatya yavaş yavaş başını kaldırdı ve güneşe döndü. Çevredeki uğur böcekleri sevinçle Fikri'nin hortumuna kondu.",
                            "O günden sonra Fikri her sabah çayıra uğradı. Çünkü doğaya iyi bakan, doğanın en güzel dostu olurdu."}),
            new Sample("Kumsalda Kayıp Deniz Kabuğu", "Pamuk", "Kumsal Köyü", "HELPING", "WARM",
                    new String[] {"places/kumsal-800.webp", "heroes/tavsan.webp", "places/kumsal-800.webp", "tales/aile-900.webp"},
                    new String[] {
                            "Kumsal Köyü'nde dalgalar kıyıya hışırdayarak vuruyordu. Pamuk kumdan bir kale yaparken ağlayan küçük bir yengeç gördü.",
                            "\"En sevdiğim deniz kabuğumu kaybettim\" dedi yengeç. Pamuk hemen kulaklarını dikti: \"Merak etme, birlikte ararız!\"",
                            "Kayaların arasına, yosunların altına baktılar. Sonunda kumların içinde pembe, parlak bir kabuk göründü.",
                            "Yengeç sevinçten yan yan dans etti. Pamuk eve dönerken düşündü: birine yardım etmek, insanın içini güneş gibi ısıtıyordu."}),
            new Sample("Leo Arkadaşını Dinliyor", "Leo", "Kumsal Köyü", "EMOTIONS", "BEDTIME",
                    new String[] {"places/kumsal-800.webp", "heroes/aslan.webp", "tales/paylasma-900.webp", "places/kumsal-800.webp"},
                    new String[] {
                            "Akşam güneşi denizi turuncuya boyarken Leo, iskelede tek başına oturan penguen arkadaşını gördü.",
                            "Penguen çok sessizdi. Leo yanına oturdu ve hiçbir şey sormadan bir süre denizi izledi.",
                            "Sonunda penguen anlattı: \"Bugün kendimi biraz yalnız hissettim.\" Leo başını salladı: \"Bunu söylediğin için teşekkür ederim.\"",
                            "İkisi yıldızlar çıkana kadar konuştu. Duygularını paylaşmak, ağır bir yükü ikiye bölmek gibiydi."}),
            new Sample("Fikri Diş Fırçalamayı Seviyor", "Fikri", "Bulut Şatosu", "DAILY_HABITS", "RHYMING",
                    new String[] {"places/bulut-800.webp", "heroes/fil.webp", "tales/kapi-900.webp", "places/bulut-800.webp"},
                    new String[] {
                            "Bulut Şatosu'nda gece oldu, Fikri esnedi tatlı tatlı. \"Uyumadan önce ne yapılır?\" diye sordu ay ışığı.",
                            "Fikri koştu lavaboya, fırçasını aldı eline. Bir aşağı bir yukarı, köpükler doldu her yere!",
                            "Dişleri bembeyaz parladı, gülümsedi aynaya. \"Temiz dişlerle uyumak, ne güzel bir sağlık!\" dedi bulutlara.",
                            "Sonra yattı yatağına, papatya tacı başucunda. Tatlı rüyalar gördü Fikri, yıldızların kucağında."}));

    private final JdbcTemplate jdbc;
    private final MediaStorage storage;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Instant now = Instant.now();
        int added = 0;
        for (int i = 0; i < SAMPLES.size(); i++) {
            Sample s = SAMPLES.get(i);
            Integer exists = jdbc.queryForObject("SELECT count(*) FROM stories WHERE title = ? AND parent_id IS NULL", Integer.class, s.title());
            if (exists != null && exists > 0) {
                continue;
            }
            Long hero = idOf("SELECT id FROM character_bibles WHERE name = ? AND is_system_preset ORDER BY id LIMIT 1", s.hero());
            Long place = idOf("SELECT id FROM location_bibles WHERE name = ? AND is_system_preset ORDER BY id LIMIT 1", s.location());
            if (hero == null || place == null) {
                log.warn("Örnek Keşfet masalı atlandı (kahraman/mekân yok): {}", s.title());
                continue;
            }
            Timestamp published = Timestamp.from(now.minus(Duration.ofHours(3L * (i + 1))));
            Long storyId = jdbc.queryForObject("""
                    INSERT INTO stories (child_id, parent_id, primary_character_id, primary_location_id, title, theme, narration_style,
                                         target_duration_minutes, personalized_used, total_scenes, status, visibility, moderation_status,
                                         published_at, saved_at, created_at)
                    VALUES (NULL, NULL, ?, ?, ?, ?, ?, 3, FALSE, ?, 'COMPLETED', 'PUBLIC', 'APPROVED', ?, ?, ?) RETURNING id""",
                    Long.class, hero, place, s.title(), s.theme(), s.style(), s.scenes().length, published, published, published);
            for (int n = 0; n < s.scenes().length; n++) {
                String key = copyImage(s.images()[n]);
                jdbc.update("""
                        INSERT INTO story_scenes (story_id, location_id, scene_number, scene_text, voice_text, image_prompt, image_url)
                        VALUES (?, ?, ?, ?, ?, ?, ?)""",
                        storyId, place, n + 1, s.scenes()[n], s.scenes()[n], "örnek masal sahnesi", key);
            }
            // Keşfet'te dinlenebilsin: örnek masalın sahne sesleri kuyruğa girer (ses sağlayıcısı tanımlıysa hazırlanır)
            jdbc.update("""
                    INSERT INTO generation_jobs (story_id, scene_id, job_type)
                    SELECT story_id, id, 'SCENE_AUDIO' FROM story_scenes WHERE story_id = ? AND audio_url IS NULL""", storyId);
            added++;
        }
        if (added > 0) {
            log.info("Keşfet'e {} örnek masal eklendi", added);
        }
    }

    private Long idOf(String sql, String name) {
        return jdbc.queryForList(sql, Long.class, name).stream().findFirst().orElse(null);
    }

    /** Sitenin çizimini medya klasörüne kopyalar; bulunamazsa sahne resimsiz kalır. */
    private String copyImage(String path) {
        String key = "seed/reels/" + path.replace('/', '-');
        if (storage.load(key).isPresent()) {
            return key;
        }
        try (InputStream in = new ClassPathResource("static/img/" + path).getInputStream()) {
            storage.store(key, in.readAllBytes());
            return key;
        } catch (IOException e) {
            log.warn("Örnek resim kopyalanamadı: {}", path);
            return null;
        }
    }
}

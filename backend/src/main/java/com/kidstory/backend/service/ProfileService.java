package com.kidstory.backend.service;

import com.kidstory.backend.dto.PasswordBytes;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.security.LoginAttemptService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Ebeveyn profili (/app/profile): hesap bilgileri, parola değiştirme, veri dışa aktarma (KVKK) ve hesabı silme.
 * Hesap silme tek bir veritabanı işlemidir: ebeveyn satırı silinince bağlı her şey veritabanı kuralıyla (ON DELETE CASCADE)
 * silinir: çocuk profilleri, masallar, sahneler, üretim işleri, cüzdan ve kredi geçmişi, oturum ve doğrulama tokenları,
 * onay kayıtları, ebeveynin kendi karakterleri ve sohbet kayıtları. Siparişler (payment_orders) mali kayıt
 * olarak kalır, kişisel veri içermez ve ebeveynle bağı kopar (V23). Dosyalar (görsel, ses, karakter portresi) işlem
 * başarıyla bittikten sonra diskten silinir; işlem geri alınırsa hiçbir dosyaya dokunulmaz.
 * Yapay zekâ kullanım kayıtları (ai_usage_events) kişisel veri içermez; masal bağlantısı kopar ve anonim kalır (karar).
 * Yayımlanmış masallar (Keşfet) silinmez, sahipsiz kalır (V15): çocuğun adı metinlerde nötr bir adla değiştirilir (gerçek
 * adla paylaşılmış olsa da), ebeveynin yazdığı metin ve adı içeren seslendirmeler silinir; sahne resimleri kalır (çocuk resimlerde zaten adsız "a small child" olarak çizilir).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileService {

    static final Locale TR = Locale.forLanguageTag("tr");
    private static final String DELETED = "[silinmiş hesap]";
    /** Korunan yayımlanmış masallarda çocuğun adının yerine geçen nötr ad (ekler buna göre çekimlenir: Minik'in, Minik'e). */
    static final String NEUTRAL_NAME = "Minik";

    /** Parolasız hesapta parola yerine yakın zamanda yapılmış Google girişi istenir. */
    private static final int GOOGLE_CONFIRM_MINUTES = 10;
    static final String GOOGLE_CONFIRM_MESSAGE = "Güvenliğiniz için çıkış yapıp Google ile yeniden giriş yapın, ardından "
            + GOOGLE_CONFIRM_MINUTES + " dakika içinde bu işlemi tekrarlayın.";

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptService loginAttempts;
    private final MediaStorage storage;
    private final ApplicationEventPublisher events;

    public record Overview(String firstName, String lastName, String email, Instant memberSince, long children, long stories,
                           boolean hasPassword) {
    }

    @Transactional(readOnly = true)
    public Overview overview(Long parentId) {
        return jdbc.query("""
                SELECT p.first_name, p.last_name, p.email, p.created_at, p.password_set,
                       (SELECT count(*) FROM child_profiles c WHERE c.parent_id = p.id AND c.is_active) AS children,
                       (SELECT count(*) FROM stories s WHERE s.parent_id = p.id AND s.saved_at IS NOT NULL) AS stories
                FROM parents p WHERE p.id = ?""",
                rs -> {
                    if (!rs.next()) {
                        throw new NotFoundException("Hesap bulunamadı");
                    }
                    return new Overview(rs.getString("first_name"), rs.getString("last_name"), rs.getString("email"),
                            rs.getTimestamp("created_at").toInstant(), rs.getLong("children"), rs.getLong("stories"),
                            rs.getBoolean("password_set"));
                }, parentId);
    }

    /** Ad ve soyad (kayıttaki kurallar: boş olamaz, en fazla 100 karakter). */
    @Transactional
    public void updateName(Long parentId, String firstName, String lastName) {
        String first = firstName == null ? "" : firstName.strip();
        String last = lastName == null ? "" : lastName.strip();
        if (first.isEmpty() || first.length() > 100) {
            throw new FieldValidationException("firstName", "Ad 1-100 karakter olmalıdır");
        }
        if (last.isEmpty() || last.length() > 100) {
            throw new FieldValidationException("lastName", "Soyad 1-100 karakter olmalıdır");
        }
        jdbc.update("UPDATE parents SET first_name = ?, last_name = ?, updated_at = now() WHERE id = ?", first, last, parentId);
    }

    /** Mevcut parola (parolasız hesapta yakın zamanlı Google girişi) doğrulanır; yeni parola kayıttaki kurala uyar (8-72 karakter). Bu cihaz dahil bütün oturumlar (web ve mobil) kapatılır. */
    @Transactional
    public void changePassword(Long parentId, String currentPassword, String newPassword) {
        confirmPassword(parentId, currentPassword, "currentPassword", "Mevcut parola yanlış");
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72) {
            throw new FieldValidationException("newPassword", "Yeni parola 8-72 karakter olmalıdır");
        }
        if (!PasswordBytes.Validator.fits(newPassword)) {
            throw new FieldValidationException("newPassword", PasswordBytes.MESSAGE);
        }
        if (passwordMatches(parentId, newPassword)) {
            throw new FieldValidationException("newPassword", "Yeni parola mevcut parolayla aynı olamaz");
        }
        jdbc.update("UPDATE parents SET password_hash = ?, password_set = TRUE, updated_at = now() WHERE id = ?", passwordEncoder.encode(newPassword), parentId);
        refreshTokens.revokeAll(parentId);
    }

    /**
     * KVKK "verilerimi indir": hesap bilgisi, telefon ve adres, çocukların takma adı ve yaşı, masal başlıkları ve sahne metinleri,
     * siparişler ve kredi hareketleri.
     * Görseller, sesler ve iç kimlikler dahil edilmez.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> export(Long parentId) {
        Overview o = overview(parentId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("olusturulma", OffsetDateTime.now().toString());
        out.put("hesap", new LinkedHashMap<>(Map.of("ad", o.firstName(), "soyad", o.lastName(), "eposta", o.email(),
                "uyelikTarihi", o.memberSince().toString(),
                "googleHesabiBagli", Boolean.TRUE.equals(jdbc.queryForObject("SELECT google_subject IS NOT NULL FROM parents WHERE id = ?",
                        Boolean.class, parentId)))));
        out.put("iletisim", jdbc.query("SELECT phone, city, address FROM billing_contacts WHERE parent_id = ?", rs -> rs.next()
                ? Map.of("telefon", rs.getString("phone"), "il", rs.getString("city"), "adres", rs.getString("address")) : null, parentId));
        List<Map<String, Object>> children = new ArrayList<>();
        jdbc.query("""
                SELECT id, name, age, favorite_animals, favorite_colors, special_interests
                FROM child_profiles WHERE parent_id = ? ORDER BY created_at""", rs -> {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("takmaAd", rs.getString("name"));
            c.put("yas", rs.getInt("age"));
            c.put("sevdigiHayvanlar", rs.getString("favorite_animals"));
            c.put("sevdigiRenkler", rs.getString("favorite_colors"));
            c.put("ilgiAlanlari", rs.getString("special_interests"));
            c.put("masallar", stories(parentId, rs.getLong("id")));
            children.add(c);
        }, parentId);
        out.put("cocuklar", children);
        out.put("kaldirilanCocuklarinMasallari", stories(parentId, null));
        out.put("siparisler", jdbc.query("""
                SELECT order_no, status, channel, amount_kurus, currency, created_at
                FROM payment_orders WHERE parent_id = ? ORDER BY created_at""", (rs, i) -> {
            Map<String, Object> order = new LinkedHashMap<>();
            order.put("siparisNo", rs.getString("order_no"));
            order.put("durum", rs.getString("status"));
            order.put("kanal", rs.getString("channel"));
            order.put("tutar", BigDecimal.valueOf(rs.getInt("amount_kurus"), 2));
            order.put("paraBirimi", rs.getString("currency"));
            order.put("tarih", rs.getTimestamp("created_at").toInstant().toString());
            return order;
        }, parentId));
        out.put("krediHareketleri", jdbc.query("""
                SELECT t.story_credit_amount, t.interactive_credit_amount, t.description, t.created_at
                FROM credit_transactions t JOIN credit_wallets w ON w.id = t.wallet_id
                WHERE w.parent_id = ? ORDER BY t.created_at, t.id""", (rs, i) -> {
            Map<String, Object> movement = new LinkedHashMap<>();
            movement.put("masalKredisi", rs.getInt("story_credit_amount"));
            movement.put("etkilesimliKredi", rs.getInt("interactive_credit_amount"));
            movement.put("aciklama", rs.getString("description"));
            movement.put("tarih", rs.getTimestamp("created_at").toInstant().toString());
            return movement;
        }, parentId));
        return out;
    }

    /** childId null ise kaldırılmış çocuk profillerinden kalan masallar. */
    private List<Map<String, Object>> stories(Long parentId, Long childId) {
        List<Map<String, Object>> list = new ArrayList<>();
        jdbc.query("""
                SELECT id, title, theme, custom_story, created_at FROM stories
                WHERE parent_id = ? AND child_id IS NOT DISTINCT FROM ? ORDER BY created_at""", rs -> {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("baslik", rs.getString("title"));
            s.put("tema", StoryCatalog.theme(com.kidstory.backend.entity.StoryEnums.Theme.valueOf(rs.getString("theme"))));
            s.put("tarih", rs.getTimestamp("created_at").toInstant().toString());
            if (rs.getString("custom_story") != null) {
                s.put("yazdiginizMasal", rs.getString("custom_story"));
            }
            s.put("sahneler", jdbc.queryForList(
                    "SELECT scene_text FROM story_scenes WHERE story_id = ? ORDER BY scene_number", String.class, rs.getLong("id")));
            list.add(s);
        }, parentId, childId == null ? new org.springframework.jdbc.core.SqlParameterValue(java.sql.Types.BIGINT, null) : childId);
        return list;
    }

    /**
     * Hesabı kalıcı olarak siler. confirmWord "SİL" olmalı (Türkçe klavyesi olmayanlar için "SIL" de kabul) ve parola doğru olmalı
     * (parolasız hesapta son 10 dakikada Google ile giriş yapılmış olmalı).
     * Hata olursa işlem geri alınır, hiçbir şey silinmez.
     */
    @Transactional
    public void deleteAccount(Long parentId, String confirmWord, String password) {
        String word = confirmWord == null ? "" : confirmWord.strip().toUpperCase(TR);
        if (!word.equals("SİL") && !word.equals("SIL")) {
            throw new FieldValidationException("confirmWord", "Onaylamak için SİL yazın");
        }
        confirmPassword(parentId, password, "password", "Parola yanlış");
        purge(parentId);
    }

    /**
     * Hesabı ve verilerini kalıcı olarak siler; onay denetimi yapmaz. Ebeveynin kendi silme isteği (deleteAccount)
     * ve yönetim panelindeki süper yönetici silmesi bunu çağırır. Çağıranın işlemi (transaction) içinde çalışır.
     */
    @Transactional
    public void purge(Long parentId) {
        String email = jdbc.query("SELECT email FROM parents WHERE id = ?", (r, i) -> r.getString(1), parentId)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Hesap bulunamadı"));

        // Silinecek dosya klasörleri: yayımlanmamış masallar (sahne görselleri, sesler, kapak),
        // ebeveynin karakterlerinin portreleri ve resimleri. Yayımlanmış masalların klasörü kalır (yalnızca sesleri silinir).
        List<String> folders = new ArrayList<>();
        jdbc.queryForList("SELECT id FROM stories WHERE parent_id = ? AND published_at IS NULL", Long.class, parentId)
                .forEach(id -> folders.add("stories/" + id));
        List<Long> characters = jdbc.queryForList("SELECT id FROM character_bibles WHERE parent_id = ?", Long.class, parentId);
        characters.forEach(id -> folders.add("characters/" + id));
        List<String> files = new ArrayList<>(characters.isEmpty() ? List.of() : jdbc.queryForList(
                "SELECT storage_key FROM library_images WHERE character_id = ANY (?)", String.class,
                (Object) characters.toArray(Long[]::new)));
        files.addAll(anonymizePublished(parentId));

        // Yönetim denetim kayıtlarında kalan e-posta adresi anonimleştirilir (kayıt yönetim geçmişi olarak kalır)
        jdbc.update("UPDATE admin_audit_logs SET details = replace(details, ?, ?) WHERE target_entity = 'parent' AND target_id = ?",
                email, DELETED, parentId);
        // Yayımlanmamış masallar açıkça silinir (sahneler, işler vb. masala bağlı kurallarla gider);
        // ebeveyn silinince yayımlanmış masalların ebeveyn ve çocuk bağlantısı boşa düşer (V15)
        jdbc.update("DELETE FROM stories WHERE parent_id = ? AND published_at IS NULL", parentId);
        int deleted = jdbc.update("DELETE FROM parents WHERE id = ?", parentId);
        if (deleted != 1) {
            throw new NotFoundException("Hesap bulunamadı");
        }
        loginAttempts.resetParent(email);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                folders.forEach(storage::deleteFolder);
                files.forEach(storage::delete);
                log.info("Ebeveyn hesabı silindi (id={}, {} klasör, {} dosya)", parentId, folders.size(), files.size());
            }
        });
    }

    /**
     * Korunan yayımlanmış masallarda çocuğun adı (masal kişiselleştirildiyse) başlık ve metinlerde nötr adla değiştirilir;
     * seslendirmeler çocuğun adını sesli okuduğu için silinir ve bekleyen ses işleri iptal edilir.
     * Dönen liste, işlem bitince diskten silinecek ses dosyalarıdır. Yeni yapay zekâ çağrısı yapılmaz.
     */
    private List<String> anonymizePublished(Long parentId) {
        List<Map<String, Object>> published = jdbc.queryForList("""
                SELECT s.id, s.title, s.personalized_used, s.share_real_name, s.child_name, c.name AS current_child_name
                FROM stories s LEFT JOIN child_profiles c ON c.id = s.child_id
                WHERE s.parent_id = ? AND s.published_at IS NOT NULL""", parentId);
        List<String> audio = new ArrayList<>();
        for (Map<String, Object> row : published) {
            long storyId = ((Number) row.get("id")).longValue();
            // Masaldaki ad ve (profil sonradan yeniden adlandırıldıysa) bugünkü ad; gerçek adla paylaşılmış olsa da silinir
            String[] names = {(String) row.get("child_name"), (String) row.get("current_child_name")};
            boolean personalized = Boolean.TRUE.equals(row.get("personalized_used"));
            boolean realName = Boolean.TRUE.equals(row.get("share_real_name"));
            jdbc.update("UPDATE stories SET title = ?, child_name = NULL, share_real_name = FALSE, custom_story = NULL WHERE id = ?",
                    ReelService.anonymize((String) row.get("title"), names), storyId);
            if (personalized) {
                for (Map<String, Object> scene : jdbc.queryForList(
                        "SELECT id, scene_text, voice_text FROM story_scenes WHERE story_id = ?", storyId)) {
                    jdbc.update("UPDATE story_scenes SET scene_text = ?, voice_text = ? WHERE id = ?",
                            ReelService.anonymize((String) scene.get("scene_text"), names),
                            ReelService.anonymize((String) scene.get("voice_text"), names),
                            scene.get("id"));
                }
            }
            audio.addAll(jdbc.queryForList(
                    "SELECT audio_url FROM story_scenes WHERE story_id = ? AND audio_url IS NOT NULL", String.class, storyId));
            jdbc.update("UPDATE story_scenes SET audio_url = NULL, audio_duration_seconds = NULL, timestamps_json = NULL WHERE story_id = ?",
                    storyId);
            jdbc.update("DELETE FROM generation_jobs WHERE story_id = ? AND job_type = 'SCENE_AUDIO'", storyId);
            if (personalized && realName) {
                // Gerçek adı okuyan ses silindi: Keşfet'te adı "Minik" okunan ses hazırlanır
                jdbc.update("INSERT INTO generation_jobs (story_id, scene_id, job_type) SELECT story_id, id, 'REEL_AUDIO' FROM story_scenes "
                        + "WHERE story_id = ? AND reel_audio_url IS NULL", storyId);
            }
        }
        return audio;
    }

    /** Açık oturumda parola onayı da giriş gibi kilitlenir: oturumu ele geçiren biri parolayı deneyerek bulamasın. */
    private void confirmPassword(Long parentId, String raw, String field, String wrongMessage) {
        Overview account = overview(parentId);
        if (!account.hasPassword()) {
            if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT COALESCE(google_confirmed_at > now() - make_interval(mins => ?), FALSE) "
                    + "FROM parents WHERE id = ?", Boolean.class, GOOGLE_CONFIRM_MINUTES, parentId))) {
                throw new FieldValidationException(field, GOOGLE_CONFIRM_MESSAGE);
            }
            return;
        }
        String email = account.email();
        if (loginAttempts.isLocked(LoginAttemptService.PARENT_CONFIRM, email)) {
            throw new FieldValidationException(field, "Çok fazla hatalı deneme yapıldı. Lütfen 15 dakika sonra tekrar deneyin.");
        }
        if (!passwordMatches(parentId, raw)) {
            if (raw != null && !raw.isEmpty() && loginAttempts.recordFailure(LoginAttemptService.PARENT_CONFIRM, email)) {
                events.publishEvent(new ParentLockedEvent(email));
            }
            throw new FieldValidationException(field, wrongMessage);
        }
        loginAttempts.reset(LoginAttemptService.PARENT_CONFIRM, email);
    }

    private boolean passwordMatches(Long parentId, String raw) {
        if (raw == null || raw.isEmpty()) {
            return false;
        }
        List<String> hash = jdbc.queryForList("SELECT password_hash FROM parents WHERE id = ?", String.class, parentId);
        return !hash.isEmpty() && passwordEncoder.matches(raw, hash.getFirst());
    }
}

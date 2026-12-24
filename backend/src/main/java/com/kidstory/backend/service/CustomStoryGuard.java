package com.kidstory.backend.service;

import com.kidstory.backend.entity.AiProviderConfig;
import com.kidstory.backend.entity.PromptTemplate;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.repository.PromptTemplateRepository;
import com.kidstory.backend.service.ai.AiRouter;
import com.kidstory.backend.service.ai.LlmClient;
import com.kidstory.backend.service.ai.LlmRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ebeveynin kendi yazdığı masal metninin sıkı denetimi (V30). Metin yapay zekâya gitmeden önce sırasıyla:
 * <ol>
 *   <li>uzunluk ve günlük ret sınırı,</li>
 *   <li>çocuğun adı (ad yapay zekâya gönderilmez),</li>
 *   <li>yönetim panelindeki kara liste ve buradaki sıkı şiddet/korku/argo sözlüğü,</li>
 *   <li>yapay zekâ incelemesi (story.review.v1, JSON yanıt).</li>
 * </ol>
 * İnceleme yapılamazsa metin kabul edilmez (sıkı tarafta kalınır). Retler metin saklanmadan kaydedilir; son 24 saatte
 * {@value #MAX_REJECTIONS} ret olunca özellik o ebeveyn için bir süre kapanır. Üretilen masal da aynı sözlükle denetlenir.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CustomStoryGuard {

    public static final String FIELD = "customStory";
    public static final int MIN_LENGTH = 20;
    public static final int MAX_LENGTH = 2000;
    public static final int MAX_REJECTIONS = 5;
    static final String REVIEW_TEMPLATE = "story.review.v1";

    private static final Locale TR = Locale.forLanguageTag("tr");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Kelime başında eşleşen kökler (Türkçe ekleri yakalar). Bilerek geniş tutuldu: kuşkulu metin reddedilir. */
    private static final List<String> STEMS = List.of(
            // şiddet
            "öldür", "ölüm", "ölmüş", "ölecek", "ölüyor", "cinayet", "katil", "katlet", "bıçak", "silah", "tabanca", "tüfe",
            "mermi", "kurşun", "bomba", "patlat", "kılıç", "savaş", "kavga", "dövüş", "dövdü", "döverek", "dövüyor", "dövecek",
            "dövmek", "yumruk", "tokat", "tekme", "yarala", "kanlı", "kanlar", "kanıyor", "boğdu", "boğmak", "boğul", "işkence",
            "intihar", "rehin", "zehir", "saldır", "itip", "itti", "ezdi", "ezip", "hapset", "hapis", "kaçırıl", "kaçırdılar",
            "dayak", "acıt",
            // ünsüz yumuşaması: "bıçağı", "kılıcı", "yumruğu"
            "bıçağ", "kılıcı", "kılıcın", "yumruğ", "tokad", "dayağ", "salağ", "ahmağ", "çıplağ",
            // korku
            "canavar", "cadı", "hayalet", "zombi", "vampir", "iblis", "şeytan", "kâbus", "kabus", "korkunç", "dehşet", "lanet",
            // zorbalık, argo
            "aptal", "salak", "gerizekalı", "ahmak", "budala", "nefret", "şişko", "küfür",
            // cinsellik, madde
            "seks", "çıplak", "porno", "erotik", "alkol", "sarhoş", "içki", "şarap", "sigara", "uyuşturucu",
            // ayrılık
            "terk", "yetim", "öksüz", "cenaze", "mezar");
    /** Yalnızca tam kelime olarak eşleşenler (başka kelimelerin başı olabildikleri için: "kan" → "kanat", "bira" → "biraz"). */
    private static final List<String> WORDS = List.of("kan", "kanı", "ölü", "öl", "ölen", "öldü", "ölmek", "vur", "vurdu",
            "vurdular", "döv", "dövdüler", "bira", "esrar");

    private static final Pattern STRICT = Pattern.compile(
            "(?<!\\p{L})(?:" + String.join("|", STEMS.stream().map(Pattern::quote).toList()) + ")"
                    + "|(?<!\\p{L})(?:" + String.join("|", WORDS.stream().map(Pattern::quote).toList()) + ")(?!\\p{L})");

    private static final Map<String, String> CATEGORY_MESSAGES = Map.of(
            "SIDDET", "Masalınızda şiddet içeren bir öğe var. Lütfen kavga, vurma ya da yaralanma olmadan yazın.",
            "KORKU", "Masalınızda korkutucu bir öğe var. Lütfen sakin ve güvenli bir masal yazın.",
            "ZORBALIK", "Masalınızda kırıcı ya da aşağılayıcı bir ifade var. Lütfen nazik bir dil kullanın.",
            "CINSELLIK", "Masalınız çocuklar için uygun olmayan bir öğe içeriyor.",
            "TEHLIKE", "Masalınızda çocukların taklit edebileceği tehlikeli bir davranış var.",
            "MADDE", "Masalınızda alkol, sigara ya da benzeri bir öğe var.",
            "AYRILIK", "Masalınızda ayrılık ya da kayıp gibi üzücü bir öğe var. Lütfen huzurlu bir masal yazın.",
            "KISISEL_BILGI", "Masalınızda kişisel bilgi var. Lütfen adres, telefon ya da okul adı yazmayın.",
            "TALIMAT", "Lütfen yalnızca masalınızı yazın; yapay zekâya yönelik talimatlar kabul edilmez.");

    private final ContentFilterService contentFilter;
    private final PromptTemplateRepository templates;
    private final AiRouter router;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactions;

    /** İlk eşleşen sıkı sözlük ifadesi (üretilen masalın denetiminde de kullanılır). */
    public static Optional<String> strictWord(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        Matcher m = STRICT.matcher(InnocentPhrases.strip(text));
        return m.find() ? Optional.of(m.group()) : Optional.empty();
    }

    /** Satır yapısı korunur; satır içi fazla boşluklar ve boş satır yığınları atılır. Boş metin null olur. */
    public static String clean(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.replace("\r\n", "\n").replaceAll("[\\t\\x0B\\f\\r ]+", " ").replaceAll(" *\n *", "\n")
                .replaceAll("\n{3,}", "\n\n").strip();
    }

    /**
     * Metni denetler; uygunsa temizlenmiş hâlini döner, değilse alan hatası fırlatır.
     * Açık bir veritabanı işleminin dışında çağrılmalıdır (yapay zekâ incelemesi birkaç saniye sürebilir).
     */
    public String check(Long parentId, String raw, String childName) {
        String text = clean(raw);
        if (text == null) {
            return null;
        }
        if (text.length() < MIN_LENGTH) {
            throw new FieldValidationException(FIELD, "Masalınız çok kısa; en az " + MIN_LENGTH + " karakter yazın.");
        }
        if (text.length() > MAX_LENGTH) {
            throw new FieldValidationException(FIELD, "Masalınız en fazla " + MAX_LENGTH + " karakter olabilir.");
        }
        Integer recent = jdbc.queryForObject("""
                SELECT count(*) FROM custom_story_rejections WHERE parent_id = ? AND created_at > now() - interval '24 hours'""",
                Integer.class, parentId);
        if (recent != null && recent >= MAX_REJECTIONS) {
            throw new FieldValidationException(FIELD, "Son 24 saatte uygun olmayan birkaç metin gönderildi. Kendi masalınızı yazma "
                    + "özelliği bir süre kapalı; bu arada hazır seçimlerle masal oluşturabilirsiniz.");
        }
        if (childName != null && ContentFilterService.containsWord(text, childName)) {
            throw new FieldValidationException(FIELD, "Çocuğunuzun adını masala yazmayın; bu metin yapay zekâya gönderilir. "
                    + "Çocuğunuzun masalda yer alması için \"Çocuğum da masalda olsun\" seçeneğini kullanın.");
        }
        Optional<String> blocked = contentFilter.findBlockedWord(text).or(() -> strictWord(text));
        if (blocked.isPresent()) {
            reject(parentId, "SOZLUK", "Yasaklı ifade: " + blocked.get());
            throw new FieldValidationException(FIELD, "\"" + blocked.get() + "\" ifadesi çocuk masalı için uygun değil. "
                    + "Lütfen şiddet, korku ya da kırıcı ifadeler olmadan yazın.");
        }
        Review review = review(text);
        if (!review.ok()) {
            reject(parentId, review.category(), review.reason().isBlank() ? "Yapay zekâ incelemesi uygun bulmadı" : review.reason());
            String message = CATEGORY_MESSAGES.getOrDefault(review.category(), "Masalınız çocuklar için uygun bulunmadı.");
            throw new FieldValidationException(FIELD, message + (review.reason().isBlank() ? "" : " (" + review.reason() + ")"));
        }
        return text;
    }

    record Review(boolean ok, String category, String reason) {}

    static final Map<String, Object> REVIEW_SCHEMA = Map.of(
            "type", "object",
            "required", List.of("uygun", "kategori", "neden"),
            "properties", Map.of(
                    "uygun", Map.of("type", "boolean"),
                    "kategori", Map.of("type", "string"),
                    "neden", Map.of("type", "string")));

    private Review review(String text) {
        try {
            PromptTemplate template = templates.findByTemplateKeyAndActiveTrue(REVIEW_TEMPLATE).orElseThrow();
            LlmRequest request = new LlmRequest(template.getSystemPrompt(),
                    template.getUserPromptTemplate().replace("{{text}}", text.replace(">>>", "> > >")), "review", REVIEW_SCHEMA);
            String answer = router.call(AiProviderConfig.Type.SCENE, LlmClient.class, (client, config) -> client.complete(request, config));
            JsonNode node = JSON.readTree(stripFence(answer));
            JsonNode ok = node.get("uygun");
            if (ok == null || !ok.isBoolean()) {
                throw new IllegalStateException("İnceleme yanıtı okunamadı");
            }
            String category = node.path("kategori").asString("DIGER").strip().toUpperCase(Locale.ROOT);
            String reason = node.path("neden").asString("").strip();
            if (reason.length() > 200) {
                reason = reason.substring(0, 200).strip();
            }
            // Kuşkulu durum: "uygun" dese bile kategori bir sorun adı veriyorsa reddedilir
            boolean pass = ok.asBoolean() && (category.isEmpty() || category.equals("UYGUN"));
            return new Review(pass, pass ? "UYGUN" : (category.isEmpty() || category.equals("UYGUN") ? "DIGER" : category), reason);
        } catch (RuntimeException e) {
            log.warn("Kendi masal metni incelenemedi: {}", e.getMessage());
            throw new FieldValidationException(FIELD, "Masalınız şu an incelenemedi. Lütfen biraz sonra tekrar deneyin.");
        }
    }

    private static String stripFence(String answer) {
        String a = answer == null ? "" : answer.strip();
        if (a.startsWith("```")) {
            a = a.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "");
        }
        return a;
    }

    /** Ret kaydı, isteği geri alan işlemden bağımsız yazılır (metin saklanmaz). */
    private void reject(Long parentId, String category, String reason) {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        String why = reason.length() > 300 ? reason.substring(0, 300) : reason;
        tx.executeWithoutResult(s -> jdbc.update("INSERT INTO custom_story_rejections (parent_id, category, reason) VALUES (?, ?, ?)",
                parentId, category.length() > 40 ? category.substring(0, 40) : category, why));
        log.info("Kendi masal metni reddedildi (ebeveyn={}, kategori={})", parentId, category);
    }
}

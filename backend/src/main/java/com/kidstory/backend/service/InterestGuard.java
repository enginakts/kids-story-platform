package com.kidstory.backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Çocuk profilindeki serbest metin (sevdiği hayvanlar, renkler, ilgi alanları) masal metni isteğiyle yapay zekâya gider.
 * Bu yüzden iki yerde denetlenir: kaydedilirken (ebeveyn hatayı alanın altında görür) ve istek kurulurken
 * (denetimden önce kaydedilmiş ya da kara liste sonradan değişmiş profiller için; uygunsuz alan isteğe eklenmez).
 */
@Component
@RequiredArgsConstructor
public class InterestGuard {

    /** CreateChildRequest'teki sınırla aynı. */
    public static final int MAX_LENGTH = 60;

    private final ContentFilterService contentFilter;

    /** Ebeveyne gösterilecek sorun; metin uygunsa boş. */
    public Optional<String> problem(String text, String childName) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        if (childName != null && ContentFilterService.containsWord(text, childName)) {
            return Optional.of("Çocuğunuzun adını buraya yazmayın; bu bilgi masal yazılırken yapay zekâya gönderilir.");
        }
        return contentFilter.findBlockedWord(text)
                .map(word -> "\"" + word + "\" ifadesi çocuklar için uygun değil. Lütfen başka bir ifade kullanın.");
    }

    /** İsteğe eklenecek hâli: tek satır, en fazla MAX_LENGTH karakter; uygun değilse boş metin. */
    public String forPrompt(String text, String childName) {
        if (problem(text, childName).isPresent()) {
            return "";
        }
        String clean = clean(text);
        return clean == null ? "" : clean.length() > MAX_LENGTH ? clean.substring(0, MAX_LENGTH).strip() : clean;
    }

    /** Satır sonları ve fazla boşluklar atılır; boş metin null olur. */
    static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip().replaceAll("\\s+", " ");
    }
}

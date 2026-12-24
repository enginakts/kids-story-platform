package com.kidstory.backend.dto;

import com.kidstory.backend.entity.StoryEnums;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Masal sihirbazı. Seçimler listelerden gelir; tek serbest metin, ebeveynin isteğe bağlı kendi masalıdır (customStory). */
public record StoryRequest(
        @NotNull(message = "Lütfen bir çocuk seçin") Long childId,
        @NotNull(message = "Lütfen bir ana karakter seçin") Long primaryCharacterId,
        @Size(max = 2, message = "En fazla 2 yan karakter seçebilirsiniz") List<Long> sideCharacterIds,
        @NotNull(message = "Lütfen bir mekân seçin") Long locationId,
        @NotNull(message = "Lütfen bir tema seçin") StoryEnums.Theme theme,
        @NotNull(message = "Lütfen bir anlatım biçimi seçin") StoryEnums.NarrationStyle narrationStyle,
        @NotNull(message = "Lütfen masal uzunluğunu seçin") StoryEnums.Length length,
        boolean includeChild,
        /** V30: ebeveynin kendi yazdığı masal (isteğe bağlı). Sıkı denetimden geçer (CustomStoryGuard). */
        @Size(max = 4000, message = "Masalınız en fazla 2000 karakter olabilir") String customStory,
        /** Sihirbazın bu gönderim için ürettiği anahtar: aynı istek yeniden gelirse ilk masal döner, ikinci kredi harcanmaz. */
        @Size(max = 64) String requestId) {
}

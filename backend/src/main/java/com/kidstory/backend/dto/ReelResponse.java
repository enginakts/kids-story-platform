package com.kidstory.backend.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Reels akışındaki paylaşılmış masal. Ebeveynin ve çocuğun kimliği yoktur: kişiselleştirilmiş masallarda çocuğun adı
 * metinde ve seslendirmede "Minik" ile değiştirilir; ebeveyn paylaşırken gerçek adı göstermeyi seçtiyse olduğu gibi kalır.
 * recipe.childId her zaman null'dır; "Ben de oluşturayım" sihirbazı izleyenin kendi çocuğunu seçtirir.
 */
public record ReelResponse(Long id, String title, String theme, String heroName, String heroSpecies, String locationName,
                           List<Scene> scenes, int likes, boolean liked, boolean mine, Instant publishedAt,
                           StoryDetailResponse.Recipe recipe) {

    public record Scene(int sceneNumber, String text, String imageUrl, String audioUrl, BigDecimal audioDurationSeconds) {
    }
}

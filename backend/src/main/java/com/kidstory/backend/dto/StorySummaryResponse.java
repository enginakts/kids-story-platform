package com.kidstory.backend.dto;

import com.kidstory.backend.entity.Story;
import com.kidstory.backend.service.StoryCatalog;
import com.kidstory.backend.service.StoryRetention;

import java.time.Instant;

public record StorySummaryResponse(Long id, String title, String status, String statusLabel, String theme,
                                   String childName, int totalScenes, Instant createdAt, boolean audioReady,
                                   boolean coverReady, boolean saved, Instant expiresAt, boolean favorite,
                                   String shareStatus, boolean shareRealName) {

    public static StorySummaryResponse from(Story s) {
        return from(s, false);
    }

    /**
     * audioReady: tüm sahnelerin sesi hazır. coverReady: kapak (1. sahnenin resmi) hazır; mobil API'de
     * /api/v1/stories/{id}/scenes/1/image adresinden alınır.
     */
    public static StorySummaryResponse from(Story s, boolean audioReady) {
        return from(s, audioReady, false);
    }

    /**
     * Reels paylaşımı: NONE (paylaşılmadı), PENDING (yönetici onayı bekleniyor), PUBLISHED (akışta),
     * REJECTED (yönetici paylaşıma uygun bulmadı).
     */
    public static String shareStatus(Story s) {
        if (s.getVisibility() != com.kidstory.backend.entity.StoryEnums.Visibility.PUBLIC) {
            return "NONE";
        }
        if (s.getPublishedAt() != null) {
            return "PUBLISHED";
        }
        return s.getModerationStatus() == com.kidstory.backend.entity.StoryEnums.ModerationStatus.REJECTED ? "REJECTED" : "PENDING";
    }

    /** favorite: ebeveyn masalı favorilerine eklemiş (yalnızca kaydedilmiş masallar favori olabilir). */
    public static StorySummaryResponse from(Story s, boolean audioReady, boolean favorite) {
        return new StorySummaryResponse(s.getId(), s.getTitle(), s.getStatus().name(), StoryCatalog.status(s.getStatus()),
                StoryCatalog.theme(s.getTheme()), s.displayChildName(), s.getTotalScenes(), s.getCreatedAt(), audioReady,
                s.getCoverImageUrl() != null, s.getSavedAt() != null, StoryRetention.expiresAt(s), favorite, shareStatus(s), s.isShareRealName());
    }
}

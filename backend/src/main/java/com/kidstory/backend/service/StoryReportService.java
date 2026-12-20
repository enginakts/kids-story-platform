package com.kidstory.backend.service;

import com.kidstory.backend.entity.Story;
import com.kidstory.backend.entity.StoryEnums;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.StoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

/**
 * Ebeveynin uygunsuz bulduğu masalı bildirmesi. Bildirilen masal yönetim panelinde "Onay bekleyen"e düşer;
 * yönetici sahneleri okuyup onaylar ya da reddeder.
 */
@Service
@RequiredArgsConstructor
public class StoryReportService {

    public static final int MAX_NOTE = 500;
    static final Set<String> REASONS = Set.of("INAPPROPRIATE", "SCARY", "IMAGE", "OTHER");

    public record ReportRow(String reason, String note, String parentEmail, LocalDateTime at) {}

    private final StoryRepository stories;
    private final JdbcTemplate jdbc;

    @Transactional
    public void report(Long parentId, Long storyId, String reason, String note) {
        if (reason == null || !REASONS.contains(reason)) {
            throw new FieldValidationException("reason", "Lütfen bir neden seçin");
        }
        String cleanNote = note == null ? null : note.strip();
        if (cleanNote != null && cleanNote.isEmpty()) {
            cleanNote = null;
        }
        if (cleanNote != null && cleanNote.length() > MAX_NOTE) {
            throw new FieldValidationException("note", "Not en fazla " + MAX_NOTE + " karakter olabilir");
        }
        // Kendi masalı ya da Reels'te yayında olan başka bir ailenin masalı bildirilebilir
        Story story = stories.findByIdAndParentId(storyId, parentId)
                .filter(s -> !StoryRetention.expired(s))
                .or(() -> stories.findById(storyId).filter(s -> s.getPublishedAt() != null))
                .orElseThrow(() -> new NotFoundException("Masal bulunamadı"));
        jdbc.update("""
                INSERT INTO story_reports (story_id, parent_id, reason, note) VALUES (?, ?, ?, ?)
                ON CONFLICT (story_id, parent_id) DO UPDATE SET reason = EXCLUDED.reason, note = EXCLUDED.note, created_at = now()""",
                storyId, parentId, reason, cleanNote);
        story.setModerationStatus(StoryEnums.ModerationStatus.PENDING);
        story.setPublishedAt(null); // yönetici yeniden onaylayana kadar Reels'ten kalkar
    }

    @Transactional(readOnly = true)
    public List<ReportRow> reports(long storyId) {
        return jdbc.query("""
                SELECT r.reason, r.note, coalesce(p.email, '[silinmiş hesap]') AS email, r.created_at
                FROM story_reports r LEFT JOIN parents p ON p.id = r.parent_id
                WHERE r.story_id = ? ORDER BY r.created_at DESC""",
                (rs, i) -> new ReportRow(rs.getString("reason"), rs.getString("note"), rs.getString("email"),
                        LocalDateTime.ofInstant(rs.getTimestamp("created_at").toInstant(), ZoneId.systemDefault())),
                storyId);
    }
}

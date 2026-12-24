package com.kidstory.backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Artık işe yaramayan kayıtları günde bir siler: tablolar sınırsız büyümez, gereksiz veri tutulmaz. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OldRecordCleaner {

    private final JdbcTemplate jdbc;

    @Value("${app.stories.cleanup-enabled:true}")
    private boolean enabled;

    @Scheduled(cron = "0 30 4 * * *", zone = "Europe/Istanbul")
    public void scheduled() {
        if (enabled) {
            runOnce();
        }
    }

    /** Silinen satır sayısını döner. Testler doğrudan çağırır. */
    public int runOnce() {
        // Süresi dolmuş ya da kapatılmış oturumlar ve bağlantılar 30 gün daha durur (yeniden kullanım tespiti, günlük e-posta sınırı)
        int deleted = jdbc.update("DELETE FROM refresh_tokens WHERE least(expires_at, coalesce(revoked_at, expires_at)) < now() - interval '30 days'")
                + jdbc.update("DELETE FROM account_tokens WHERE expires_at < now() - interval '30 days'")
                // Kullanım raporu bu ayı ve son 14 günü gösterir; 13 ay, yıllık karşılaştırma için yeter
                + jdbc.update("DELETE FROM ai_usage_events WHERE created_at < now() - interval '13 months'")
                + jdbc.update("DELETE FROM api_key_events WHERE created_at < now() - interval '90 days'");
        if (deleted > 0) {
            log.info("{} eski kayıt temizlendi", deleted);
        }
        return deleted;
    }
}

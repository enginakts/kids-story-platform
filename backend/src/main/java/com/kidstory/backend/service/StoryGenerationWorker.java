package com.kidstory.backend.service;

import com.kidstory.backend.service.ai.UsageMeter;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Veritabanı kuyruğundan (generation_jobs) iş alır. Metin, resim ve ses ayrı şeritlerde, her biri az sayıda paralel
 * işçiyle yürür: resimler birikse de yeni masal beklemez. FOR UPDATE SKIP LOCKED sayesinde iki işçi (ya da iki sunucu)
 * aynı işi almaz. Yarıda kalan (RUNNING) işler 10 dakika sonra yeniden denenir; deneme hakkı bittiyse başarısız sayılır.
 */
@Component
@RequiredArgsConstructor
public class StoryGenerationWorker {

    private static final Logger log = LoggerFactory.getLogger(StoryGenerationWorker.class);

    /** Aynı masalın resimleri sırayla çizilir: karakter portresi bir kez üretilir, sonraki sahneler onu kullanır. */
    enum Lane {
        TEXT("job_type = 'STORY_TEXT'"),
        IMAGE("job_type = 'SCENE_IMAGE' AND NOT EXISTS (SELECT 1 FROM generation_jobs r WHERE r.story_id = generation_jobs.story_id "
                + "AND r.job_type = 'SCENE_IMAGE' AND r.status = 'RUNNING')"),
        AUDIO("job_type IN ('SCENE_AUDIO', 'REEL_AUDIO')");

        private final String condition;

        Lane(String condition) {
            this.condition = condition;
        }
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final StoryGenerationService generation;
    private final StoryAudioService audio;
    private final StoryImageService images;

    /** false ise zamanlanmış çalışma durur (testler runOnce'ı doğrudan çağırır). */
    @Value("${app.generation.worker-enabled:true}")
    private boolean enabled;

    @Value("${app.generation.text-workers:2}")
    private int textWorkers;

    @Value("${app.generation.image-workers:2}")
    private int imageWorkers;

    @Value("${app.generation.audio-workers:1}")
    private int audioWorkers;

    private final ExecutorService pool = Executors.newCachedThreadPool(Thread.ofPlatform().name("masal-isci-", 1).factory());
    private final Map<Lane, AtomicInteger> busy = Map.of(Lane.TEXT, new AtomicInteger(), Lane.IMAGE, new AtomicInteger(),
            Lane.AUDIO, new AtomicInteger());

    /** Boş işçisi olan şeritlerde bekleyen iş kadar işçi başlatır; işler arka planda yürür. */
    @Scheduled(fixedDelayString = "${app.generation.poll-ms:2000}", initialDelayString = "${app.generation.poll-ms:2000}")
    public void poll() {
        if (!enabled) {
            return;
        }
        recoverStuck();
        start(Lane.TEXT, textWorkers);
        start(Lane.IMAGE, imageWorkers);
        start(Lane.AUDIO, audioWorkers);
    }

    private void start(Lane lane, int limit) {
        AtomicInteger running = busy.get(lane);
        int free = Math.max(1, limit) - running.get();
        if (free <= 0) {
            return;
        }
        Integer waiting = jdbc.queryForObject("SELECT count(*) FROM generation_jobs WHERE status = 'QUEUED' AND run_after <= now() AND "
                + lane.condition, Integer.class);
        for (int i = 0; i < Math.min(free, waiting == null ? 0 : waiting); i++) {
            running.incrementAndGet();
            pool.execute(() -> {
                try {
                    while (!pool.isShutdown() && run(lane.condition)) {
                        // şeritte iş kaldıkça devam
                    }
                } catch (RuntimeException e) {
                    log.error("Üretim işçisi durdu; sıradaki yoklamada yeniden başlar", e);
                } finally {
                    running.decrementAndGet();
                }
            });
        }
    }

    /** Kapanırken süren işlerin bitmesi kısa süre beklenir; yetişmeyen iş 10 dakika sonra yeniden denenir. */
    @PreDestroy
    void stop() throws InterruptedException {
        pool.shutdown();
        if (!pool.awaitTermination(20, TimeUnit.SECONDS)) {
            pool.shutdownNow();
        }
    }

    /** Türü ne olursa olsun sıradaki işi alıp işler; kuyruk boşsa false döner. Testler doğrudan çağırır. */
    public boolean runOnce() {
        recoverStuck();
        return run("TRUE");
    }

    /** Çöken sunucuda yarıda kalan işler: normal hata gibi işlenir, yani deneme hakkı bittiyse masal başarısız olur ve kredi iade edilir. */
    void recoverStuck() {
        List<Map<String, Object>> stuck = tx.execute(s -> jdbc.queryForList("""
                UPDATE generation_jobs SET started_at = now()
                WHERE id IN (SELECT id FROM generation_jobs WHERE status = 'RUNNING' AND started_at < now() - interval '10 minutes'
                             FOR UPDATE SKIP LOCKED)
                RETURNING id, job_type"""));
        for (Map<String, Object> job : stuck == null ? List.<Map<String, Object>>of() : stuck) {
            fail(((Number) job.get("id")).longValue(), (String) job.get("job_type"),
                    new IllegalStateException("İş yarıda kaldı (sunucu yeniden başlamış olabilir)"));
        }
    }

    private boolean run(String condition) {
        // Öncelik: masal metni, sonra sahne resimleri, sonra sesler
        List<Map<String, Object>> claimed = tx.execute(s -> jdbc.queryForList("""
                UPDATE generation_jobs SET status = 'RUNNING', started_at = now(), attempt_count = attempt_count + 1
                WHERE id = (SELECT id FROM generation_jobs
                            WHERE status = 'QUEUED' AND run_after <= now() AND job_type IN ('STORY_TEXT', 'SCENE_IMAGE', 'SCENE_AUDIO', 'REEL_AUDIO')
                              AND %s
                            ORDER BY CASE job_type WHEN 'STORY_TEXT' THEN 0 WHEN 'SCENE_IMAGE' THEN 1 WHEN 'SCENE_AUDIO' THEN 2 ELSE 3 END, run_after, id
                            LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING id, job_type, story_id""".formatted(condition)));
        if (claimed == null || claimed.isEmpty()) {
            return false;
        }
        Long jobId = ((Number) claimed.getFirst().get("id")).longValue();
        String type = (String) claimed.getFirst().get("job_type");
        Object storyId = claimed.getFirst().get("story_id");
        // Kullanım raporu: bu işteki dış çağrılar hangi masal ve iş için (V14)
        UsageMeter.context(storyId == null ? null : ((Number) storyId).longValue(), jobId);
        try {
            switch (type) {
                case "STORY_TEXT" -> {
                    StoryGenerationService.Prepared prepared = generation.prepare(jobId);
                    generation.complete(prepared, generation.generate(prepared));
                }
                case "SCENE_IMAGE" -> {
                    StoryImageService.Prepared prepared = images.prepare(jobId);
                    images.complete(prepared, images.generate(prepared));
                }
                default -> {
                    StoryAudioService.Prepared prepared = audio.prepare(jobId);
                    audio.complete(prepared, audio.synthesize(prepared));
                }
            }
        } catch (Exception e) {
            fail(jobId, type, e);
        } finally {
            UsageMeter.clearContext();
        }
        return true;
    }

    private void fail(Long jobId, String type, Exception e) {
        try {
            switch (type) {
                case "STORY_TEXT" -> generation.fail(jobId, e);
                case "SCENE_IMAGE" -> images.fail(jobId, e);
                default -> audio.fail(jobId, e);
            }
        } catch (Exception inner) {
            log.error("Üretim işi hatası kaydedilemedi (job={})", jobId, inner);
        }
    }
}

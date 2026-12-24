package com.kidstory.backend.service.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

/** Anahtar halkası (V22): kota/yetki hatasında anahtar kapanır ve aynı çağrı yedek anahtarla yapılır. */
class ApiKeyRingTests {

    /** Bellekte durum: kapatılan anahtarlar ve nedenleri. */
    static class Memory implements ApiKeyStates {
        final Map<Integer, Integer> disabled = new HashMap<>();
        final List<Integer> used = new ArrayList<>();
        final Map<Integer, Duration> rests = new HashMap<>();
        int exhausted;

        @Override
        public boolean usable(String service, int slot) {
            return !disabled.containsKey(slot);
        }

        @Override
        public void used(String service, int slot) {
            used.add(slot);
        }

        @Override
        public void autoDisable(String service, int slot, int status, String reason, Duration rest) {
            disabled.put(slot, status);
            rests.put(slot, rest);
        }

        @Override
        public int current(String service) {
            return used.isEmpty() ? 0 : used.getLast();
        }

        @Override
        public void exhausted(String service, String reason) {
            exhausted++;
        }
    }

    private final Memory states = new Memory();
    private final ApiKeyRing ring = new ApiKeyRing("gemini-tts", List.of(
            new ApiCredential(1, "GEMINI_API_KEY", "birincil-anahtar-1111", null, null),
            new ApiCredential(2, "GEMINI_API_KEY_2", "yedek-anahtar-2222", null, null),
            new ApiCredential(3, "GEMINI_API_KEY_3", "yedek-anahtar-3333", null, null)), states);

    @Test
    void quotaErrorDisablesKeyAndSameCallUsesBackup() {
        String result = ring.call(key -> {
            if (key.slot() == 1) {
                throw new RateLimitedException("Gemini TTS", 30);
            }
            return "ses:" + key.secret();
        });
        assertThat(result).isEqualTo("ses:yedek-anahtar-2222");
        assertThat(states.disabled).containsEntry(1, 429);
        // Sonraki çağrı doğrudan yedekle başlar
        assertThat(ring.call(ApiCredential::envName)).isEqualTo("GEMINI_API_KEY_2");
        assertThat(states.used).containsExactly(1, 2, 2);
    }

    @Test
    void rejectedKeyIsDisabledButBusyProviderIsNot() {
        assertThat(ring.<Integer>call(key -> {
            if (key.slot() == 1) {
                throw new KeyRejectedException("Murf karakter kotası bitti (HTTP 402)", 402);
            }
            return key.slot();
        })).isEqualTo(2);
        assertThat(states.disabled).containsEntry(1, 402);

        // 503 (yoğun): anahtarla ilgisi yok; kapatılmaz, hata sağlayıcı yönlendiricisine gider
        assertThatThrownBy(() -> ring.call(key -> {
            throw new RateLimitedException("Gemini TTS", 30, 503);
        })).isInstanceOf(RateLimitedException.class);
        assertThat(states.disabled).doesNotContainKey(2);
        // Diğer hatalar da anahtarı kapatmaz
        assertThatThrownBy(() -> ring.call(key -> {
            throw new IllegalStateException("boş yanıt");
        })).hasMessage("boş yanıt");
        assertThat(states.disabled).hasSize(1);
    }

    @Test
    void whenAllKeysFailOrAreClosedProviderIsSkipped() {
        assertThatThrownBy(() -> ring.call(key -> {
            throw new RateLimitedException("Gemini TTS", 30);
        })).isInstanceOf(RateLimitedException.class);
        assertThat(states.disabled).containsOnlyKeys(1, 2, 3);
        assertThat(ring.hasUsable()).isFalse();
        assertThat(states.exhausted).isEqualTo(1);
        assertThatThrownBy(() -> ring.call(ApiCredential::secret))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("açık API anahtarı yok");
    }

    /** 1 dolunca 2, 2 dolunca 3, sonra yeniden 1: birincinin kotası yenilense de kullanılan anahtar bitene kadar sürer. */
    @Test
    void keysRotateAndReturnToTheFirst() {
        ring.call(key -> { if (key.slot() == 1) throw new RateLimitedException("Gemini TTS", 30); return 0; });
        states.disabled.clear(); // birincinin kotası yenilendi
        assertThat(ring.<Integer>call(ApiCredential::slot)).isEqualTo(2);
        assertThat(ring.<Integer>call(key -> { if (key.slot() != 1) throw new RateLimitedException("Gemini TTS", 30); return key.slot(); })).isEqualTo(1);
        assertThat(states.used).containsExactly(1, 2, 2, 2, 3, 1);
    }

    @Test
    void minuteLimitRestsBrieflyButDailyQuotaClosesTheKey() {
        record Case(String body, String retryAfter, boolean brief, long seconds) { }
        for (Case c : List.of(
                new Case("{\"quotaId\":\"GenerateRequestsPerMinutePerProjectPerModel-FreeTier\",\"retryDelay\":\"34.2s\"}", null, true, 35),
                new Case("{\"quotaId\":\"GenerateRequestsPerDayPerProjectPerModel-FreeTier\",\"retryDelay\":\"34s\"}", null, false, 34),
                new Case("Rate limit reached ... tokens per minute (TPM)", "7.5", true, 8),
                new Case("Rate limit reached ... requests per day (RPD)", "600", false, 600),
                new Case("you have used up your daily free allocation of 10,000 neurons", null, false, 30),
                new Case("", null, false, 30))) {
            HttpHeaders headers = new HttpHeaders();
            if (c.retryAfter() != null) headers.set("retry-after", c.retryAfter());
            RateLimitedException e = RateLimitedException.from("X", HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "", headers,
                    c.body().getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));
            assertThat(e.isShortLimit()).as(c.body()).isEqualTo(c.brief());
            assertThat(e.getRetryAfterSeconds()).as(c.body()).isEqualTo(c.seconds());
            states.disabled.clear();
            ring.call(key -> { if (key.slot() == states.used.getLast() && states.disabled.isEmpty()) throw e; return 0; });
            assertThat(states.rests.values().stream().anyMatch(d -> d != null && d.toSeconds() == c.seconds())).as(c.body()).isEqualTo(c.brief());
            states.rests.clear();
        }
    }

    @Test
    void credentialNeverPrintsTheSecret() {
        ApiCredential key = new ApiCredential(2, "GROQ_API_KEY_2", "gsk_cok-gizli-anahtar-9876", null, null);
        assertThat(key.masked()).isEqualTo("••••9876");
        assertThat(key.toString()).doesNotContain("gizli").contains("GROQ_API_KEY_2");
    }
}

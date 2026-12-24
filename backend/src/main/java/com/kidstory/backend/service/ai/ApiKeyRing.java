package com.kidstory.backend.service.ai;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bir servisin (ör. gemini-tts) .env'deki anahtarları, dönüşümlü. Kullanılan anahtar kotası dolana kadar kullanılır;
 * 401/402/403 ya da 429 alırsa otomatik kapatılır ve aynı çağrı sıradaki anahtarla denenir (sonuncudan sonra yeniden
 * birinciye dönülür). Dakikalık hız sınırında anahtar kapanmaz, bildirilen süre kadar dinlenir. Açık anahtar
 * kalmazsa hata yönlendiriciye (AiRouter) döner ve o da sıradaki sağlayıcıya geçer.
 */
public final class ApiKeyRing {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyRing.class);

    private final String service;
    private final List<ApiCredential> credentials;
    private final ApiKeyStates states;

    public ApiKeyRing(String service, List<ApiCredential> credentials, ApiKeyStates states) {
        this.service = service;
        this.credentials = List.copyOf(credentials);
        this.states = states;
    }

    /** Tek anahtar, durum kaydı yok (birim testleri ve doğrudan kurulan adaptörler). */
    public static ApiKeyRing single(String service, String secret) {
        return new ApiKeyRing(service, List.of(ApiCredential.of(secret)), ApiKeyStates.ALWAYS);
    }

    public String service() {
        return service;
    }

    public List<ApiCredential> credentials() {
        return credentials;
    }

    public boolean hasUsable() {
        return credentials.stream().anyMatch(c -> states.usable(service, c.slot()));
    }

    public <R> R call(Function<ApiCredential, R> attempt) {
        RuntimeException last = null;
        for (ApiCredential credential : rotation()) {
            if (!states.usable(service, credential.slot())) {
                continue;
            }
            states.used(service, credential.slot());
            try {
                return attempt.apply(credential);
            } catch (RateLimitedException e) {
                if (e.getStatus() != 429) {
                    throw e; // 503: sağlayıcı yoğun, anahtarla ilgisi yok
                }
                disable(credential, 429, e.getMessage(), e.isShortLimit() ? Duration.ofSeconds(e.getRetryAfterSeconds()) : null);
                last = e;
            } catch (KeyRejectedException e) {
                disable(credential, e.getStatus(), e.getMessage(), null);
                last = e;
            }
        }
        if (!hasUsable()) {
            states.exhausted(service, last == null ? null : last.getMessage());
        }
        if (last == null) {
            throw new IllegalStateException(service + " için açık API anahtarı yok");
        }
        throw last;
    }

    /** En son kullanılan anahtardan başlayan sıra: 2 kullanılıyorsa 2, 1. */
    private List<ApiCredential> rotation() {
        int current = credentials.size() < 2 ? 0 : states.current(service);
        List<ApiCredential> order = new ArrayList<>(credentials);
        for (int i = 0; i < credentials.size(); i++) {
            if (credentials.get(i).slot() == current) {
                Collections.rotate(order, -i);
            }
        }
        return order;
    }

    private void disable(ApiCredential credential, int status, String reason, Duration rest) {
        log.warn("{} anahtarı {} {} (HTTP {}); varsa sıradaki anahtara geçiliyor", service, credential,
                rest == null ? "otomatik kapatıldı" : rest.toSeconds() + " sn dinlendiriliyor", status);
        states.autoDisable(service, credential.slot(), status, reason, rest);
    }
}

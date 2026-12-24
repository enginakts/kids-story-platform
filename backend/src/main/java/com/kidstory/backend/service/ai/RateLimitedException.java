package com.kidstory.backend.service.ai;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sağlayıcı hız/kota sınırı (HTTP 429) ya da yoğunluk (HTTP 503). İş, retryAfterSeconds sonra yeniden denenir.
 * 429'da anahtar halkası o anahtarı otomatik kapatıp yedeğe geçer; 503 anahtarla ilgili değildir, kapatılmaz.
 */
@Getter
public class RateLimitedException extends RuntimeException {

    private static final Pattern DAILY = Pattern.compile("(?i)per[\\s_-]?day|daily|per[\\s_-]?month|monthly|\\b[RT]PD\\b");
    private static final Pattern MINUTE = Pattern.compile("(?i)per[\\s_-]?minute|\\b[RT]PM\\b");
    private static final Pattern RETRY_DELAY = Pattern.compile("\"retryDelay\"\\s*:\\s*\"([0-9.]+)s\"");

    private final long retryAfterSeconds;
    private final int status;
    /** true: dakikalık hız sınırı; anahtar yalnızca kısa süre dinlenir. false: günlük kota (ya da belirsiz). */
    private final boolean shortLimit;

    public RateLimitedException(String provider, long retryAfterSeconds) {
        this(provider, retryAfterSeconds, 429);
    }

    public RateLimitedException(String provider, long retryAfterSeconds, int status) {
        super(provider + (status == 503 ? " şu an yoğun" : " hız sınırına ulaşıldı"));
        this.retryAfterSeconds = retryAfterSeconds;
        this.status = status;
        this.shortLimit = false;
    }

    private RateLimitedException(String provider, long retryAfterSeconds, int status, boolean shortLimit) {
        super(provider + (status == 503 ? " şu an yoğun" : shortLimit ? " dakikalık hız sınırına ulaşıldı" : " kotası doldu"));
        this.retryAfterSeconds = retryAfterSeconds;
        this.status = status;
        this.shortLimit = shortLimit;
    }

    /**
     * Sağlayıcının 429/503 yanıtından. Gövdede günlük kota işareti varsa (Gemini "PerDay", Groq "per day", Cloudflare
     * "daily free allocation") kota dolmuştur; dakikalık sınır ya da kısa bekleme süresi bildirildiyse geçicidir.
     * Gövde hiçbir yere yazılmaz (istek metnini içerebilir).
     */
    static RateLimitedException from(String provider, RestClientResponseException e) {
        String body = e.getResponseBodyAsString();
        String header = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("retry-after");
        Matcher delay = RETRY_DELAY.matcher(body);
        Long wait = seconds(header != null ? header : delay.find() ? delay.group(1) : null);
        boolean brief = !DAILY.matcher(body).find() && (MINUTE.matcher(body).find() || wait != null && wait <= 3600);
        return new RateLimitedException(provider, wait == null ? 30 : wait, e.getStatusCode().value(), brief);
    }

    private static Long seconds(String value) {
        try {
            return value == null ? null : Math.max(1, (long) Math.ceil(Double.parseDouble(value)));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

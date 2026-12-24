package com.kidstory.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;

/** Aynı hesaba art arda hatalı girişte hesabı geçici olarak kilitler (parola deneme saldırısına karşı). */
@Service
public class LoginAttemptService {

    public static final String PARENT = "parent";
    /** Oturum açıkken parola soran işlemler (parola değiştirme, hesap silme). */
    public static final String PARENT_CONFIRM = "parent-confirm";

    private final int maxFailures;
    private final FixedWindowRateLimiter failures;

    LoginAttemptService(@Value("${app.security.login-max-failures}") int maxFailures,
                        @Value("${app.security.login-lock-minutes}") int lockMinutes) {
        this.maxFailures = maxFailures;
        this.failures = new FixedWindowRateLimiter(maxFailures, Duration.ofMinutes(lockMinutes), Clock.systemUTC());
    }

    public boolean isLocked(String realm, String login) {
        return failures.isBlocked(key(realm, login));
    }

    /** Hatalı denemeyi sayar; hesap tam bu denemeyle kilitlendiyse true döner. */
    public boolean recordFailure(String realm, String login) {
        return failures.increment(key(realm, login)) == maxFailures;
    }

    public void reset(String realm, String login) {
        failures.reset(key(realm, login));
    }

    /** Ebeveynin hem giriş hem parola onayı kilidini kaldırır. */
    public void resetParent(String email) {
        reset(PARENT, email);
        reset(PARENT_CONFIRM, email);
    }

    private static String key(String realm, String login) {
        return realm + ":" + login.trim().toLowerCase(Locale.ROOT);
    }
}

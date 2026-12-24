package com.kidstory.backend.security;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;

import java.util.function.Consumer;

/** Web formu, yönetici formu ve mobil API girişi aynı kilitleme kuralından geçer. */
public class ThrottledAuthenticationProvider implements AuthenticationProvider {

    private final AuthenticationProvider delegate;
    private final LoginAttemptService attempts;
    private final String realm;
    private final Consumer<Authentication> onSuccess;
    private final Consumer<String> onLocked;

    public ThrottledAuthenticationProvider(AuthenticationProvider delegate, LoginAttemptService attempts, String realm,
                                           Consumer<Authentication> onSuccess, Consumer<String> onLocked) {
        this.delegate = delegate;
        this.attempts = attempts;
        this.realm = realm;
        this.onSuccess = onSuccess;
        this.onLocked = onLocked;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String login = authentication.getName();
        if (attempts.isLocked(realm, login)) {
            throw new LockedException("Çok fazla hatalı deneme");
        }
        try {
            Authentication result = delegate.authenticate(authentication);
            attempts.reset(realm, login);
            onSuccess.accept(result);
            return result;
        } catch (BadCredentialsException e) {
            if (attempts.recordFailure(realm, login)) {
                onLocked.accept(login);
            }
            throw e;
        }
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return delegate.supports(authentication);
    }
}

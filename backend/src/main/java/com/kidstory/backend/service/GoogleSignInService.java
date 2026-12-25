package com.kidstory.backend.service;

import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.exception.GoogleSignInException;
import com.kidstory.backend.exception.GoogleSignInException.Reason;
import com.kidstory.backend.exception.InvalidTokenException;
import com.kidstory.backend.repository.ParentRepository;
import com.kidstory.backend.security.AccountActivityService;
import com.kidstory.backend.security.LoginAttemptService;
import com.kidstory.backend.security.SecureTokens;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Google kimliğini ebeveyn hesabına bağlar; uygulamadan başlayan girişin sonucunu tek kullanımlık kodla uygulamaya taşır. */
@Service
@RequiredArgsConstructor
public class GoogleSignInService {

    private final ParentRepository parents;
    private final AuthService auth;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptService loginAttempts;
    private final AccountActivityService activity;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    /** passwordClosed: hesabın eski parolası bu girişte geçersiz kılındı. */
    public record Account(Long id, String email, String firstName, boolean passwordClosed) {
    }

    /**
     * Var olan hesapla giriş; hesap yoksa boş döner (önce ebeveyn onayı alınır).
     * Aynı e-postayla açılmış hesap ilk girişte Google hesabına bağlanır. E-postası hiç doğrulanmamış hesabı adresin sahibi
     * olmayan biri açmış olabilir: onun bildiği parola ve açık oturumlar geçersiz kılınır.
     */
    @Transactional
    public Optional<Account> signIn(GoogleClient.Identity identity) {
        Parent parent = parents.findByGoogleSubject(identity.subject()).orElse(null);
        boolean passwordClosed = false;
        if (parent == null) {
            parent = parents.findByEmail(identity.email()).orElse(null);
            if (parent == null) {
                return Optional.empty();
            }
            // Adres başka bir Google hesabına bağlıysa ya da bugünkü sahibi kesin değilse hesap devredilmez
            if (parent.getGoogleSubject() != null || !identity.authoritative()) {
                throw new GoogleSignInException(Reason.PASSWORD_REQUIRED);
            }
            requireActive(parent);
            parent.setGoogleSubject(identity.subject());
            if (!parent.isEmailVerified()) {
                parent.setEmailVerified(true);
                closePassword(parent);
                passwordClosed = true;
            }
        }
        requireActive(parent);
        parent.setGoogleConfirmedAt(Instant.now());
        parents.flush();
        if (passwordClosed) {
            refreshTokens.revokeAll(parent.getId());
            loginAttempts.resetParent(parent.getEmail());
        }
        activity.recordLogin(LoginAttemptService.PARENT, parent.getId());
        return Optional.of(new Account(parent.getId(), parent.getEmail(), parent.getFirstName(), passwordClosed));
    }

    /** Onay verildikten sonra yeni hesap. E-postayı Google doğruladığı için ayrıca doğrulama e-postası gönderilmez. */
    @Transactional
    public Account register(GoogleClient.Identity identity, String firstName, String lastName, String ipAddress) {
        Optional<Account> existing = signIn(identity); // onay beklerken hesap açılmış olabilir
        if (existing.isPresent()) {
            return existing.get();
        }
        Parent parent = new Parent();
        parent.setEmail(identity.email());
        parent.setFirstName(firstName.trim());
        parent.setLastName(lastName.trim());
        parent.setEmailVerified(true);
        parent.setGoogleSubject(identity.subject());
        parent.setGoogleConfirmedAt(Instant.now());
        closePassword(parent);
        auth.open(parent, ipAddress);
        parents.flush();
        activity.recordLogin(LoginAttemptService.PARENT, parent.getId());
        return new Account(parent.getId(), parent.getEmail(), parent.getFirstName(), false);
    }

    /** ticket tarayıcıdaki adrese yazılır, secret uygulamada kalır: kodu ele geçiren başka bir uygulama giriş yapamaz. */
    public record AppLogin(String ticket, String secret) {
    }

    @Transactional
    public AppLogin startApp() {
        jdbc.update("DELETE FROM google_app_logins WHERE expires_at < now()");
        AppLogin login = new AppLogin(SecureTokens.generate(), SecureTokens.generate());
        jdbc.update("INSERT INTO google_app_logins (ticket_hash, secret_hash, expires_at) VALUES (?, ?, now() + interval '15 minutes')",
                SecureTokens.hash(login.ticket()), SecureTokens.hash(login.secret()));
        return login;
    }

    /** Tarayıcıdaki giriş bitti: uygulamaya dönecek tek kullanımlık kod. */
    @Transactional
    public String completeApp(String ticket, Long parentId) {
        String code = SecureTokens.generate();
        int updated = jdbc.update("""
                UPDATE google_app_logins SET code_hash = ?, parent_id = ?, expires_at = now() + interval '5 minutes'
                WHERE ticket_hash = ? AND parent_id IS NULL AND expires_at > now()""",
                SecureTokens.hash(code), parentId, SecureTokens.hash(ticket));
        if (updated != 1) {
            throw new GoogleSignInException(Reason.FAILED);
        }
        return code;
    }

    /** Kod ve uygulamadaki gizli değer birlikte doğruysa hesabı verir; kod bir kez kullanılır. */
    @Transactional
    public Long finishApp(String code, String secret) {
        return jdbc.query("""
                DELETE FROM google_app_logins l USING parents p
                WHERE l.code_hash = ? AND l.secret_hash = ? AND l.expires_at > now() AND p.id = l.parent_id AND p.is_active
                RETURNING l.parent_id""", (r, i) -> r.getLong(1), SecureTokens.hash(code), SecureTokens.hash(secret))
                .stream().findFirst().orElseThrow(InvalidTokenException::new);
    }

    /** Kimsenin bilmediği rastgele bir parola: e-postayla girişte yanıt süresi parolalı hesapla aynı kalır. */
    private void closePassword(Parent parent) {
        parent.setPasswordHash(passwordEncoder.encode(SecureTokens.generate()));
        parent.setPasswordSet(false);
    }

    private static void requireActive(Parent parent) {
        if (!parent.isActive()) {
            throw new GoogleSignInException(Reason.SUSPENDED);
        }
    }
}

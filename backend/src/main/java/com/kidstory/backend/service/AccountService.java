package com.kidstory.backend.service;

import com.kidstory.backend.entity.AccountToken;
import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.exception.EmailDeliveryException;
import com.kidstory.backend.exception.InvalidTokenException;
import com.kidstory.backend.exception.TooManyRequestsException;
import com.kidstory.backend.repository.AccountTokenRepository;
import com.kidstory.backend.repository.ParentRepository;
import com.kidstory.backend.security.FixedWindowRateLimiter;
import com.kidstory.backend.security.LoginAttemptService;
import com.kidstory.backend.security.SecureTokens;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/** E-posta doğrulama ve parola sıfırlama. */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    private static final Duration VERIFY_TTL = Duration.ofHours(24);
    private static final Duration RESET_TTL = Duration.ofHours(1);
    /** Ebeveynin doğrulama e-postasını yeniden istemesi: iki gönderim arası bekleme ve 24 saatteki üst sınır (kayıttaki dahil). */
    static final Duration VERIFY_WAIT = Duration.ofMinutes(3);
    static final int VERIFY_DAILY_MAX = 5;
    /** Kilit uyarısı: hesabı art arda kilitleyen biri sahibinin gelen kutusunu doldurmasın. */
    private static final int LOCK_MAILS_PER_DAY = 3;

    private final ParentRepository parents;
    private final AccountTokenRepository tokens;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptService loginAttempts;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender email;
    private final String baseUrl;
    private final MailQueue queue;
    private final TransactionTemplate newTransaction;
    private final JdbcTemplate jdbc;
    private final FixedWindowRateLimiter lockMails = new FixedWindowRateLimiter(LOCK_MAILS_PER_DAY, Duration.ofDays(1), Clock.systemUTC());

    AccountService(ParentRepository parents, AccountTokenRepository tokens, RefreshTokenService refreshTokens,
                   LoginAttemptService loginAttempts, PasswordEncoder passwordEncoder, EmailSender email,
                   @Value("${app.base-url}") String baseUrl, MailQueue queue,
                   PlatformTransactionManager transactions, JdbcTemplate jdbc) {
        this.parents = parents;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
        this.loginAttempts = loginAttempts;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.queue = queue;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.jdbc = jdbc;
    }

    @TransactionalEventListener
    public void onRegistered(ParentRegisteredEvent event) {
        try {
            // Gönderilemezse token da geri alınır; yeniden isteme beklemesi başlamaz
            newTransaction.executeWithoutResult(status -> sendVerification(event.parentId()));
        } catch (RuntimeException e) {
            // Kayıt geri alınmaz; ebeveyn bağlantıyı panelden yeniden isteyebilir.
            log.warn("Doğrulama e-postası gönderilemedi (parentId={}): {}", event.parentId(), e.toString());
        }
    }

    /** Ebeveynin kendi isteği: 3 dakikada bir, 24 saatte en çok 5 e-posta. */
    @Transactional
    public void resendVerification(Long parentId) {
        // Eşzamanlı istekler sırayla sayılsın
        jdbc.queryForList("SELECT id FROM parents WHERE id = ? FOR UPDATE", Long.class, parentId);
        if (!parents.findById(parentId).orElseThrow().isEmailVerified()) {
            Instant now = Instant.now();
            List<Instant> sent = tokens.issuedSince(parentId, AccountToken.Type.EMAIL_VERIFICATION, now.minus(Duration.ofDays(1)));
            if (sent.size() >= VERIFY_DAILY_MAX) {
                Duration left = Duration.between(now, sent.get(VERIFY_DAILY_MAX - 1).plus(Duration.ofDays(1)));
                throw new TooManyRequestsException("Bir günde en fazla " + VERIFY_DAILY_MAX
                        + " doğrulama e-postası gönderilebilir. " + remaining(left) + " sonra yeniden isteyebilirsiniz.", left);
            }
            if (!sent.isEmpty() && sent.getFirst().plus(VERIFY_WAIT).isAfter(now)) {
                Duration left = Duration.between(now, sent.getFirst().plus(VERIFY_WAIT));
                throw new TooManyRequestsException("Doğrulama e-postası az önce gönderildi. " + remaining(left)
                        + " sonra yeniden isteyebilirsiniz.", left);
            }
            sendVerification(parentId);
        }
    }

    static String remaining(Duration left) {
        long seconds = Math.max(1, left.toSeconds());
        if (seconds >= 3600) {
            return (seconds + 3599) / 3600 + " saat";
        }
        return seconds >= 60 ? seconds / 60 + " dakika" + (seconds % 60 == 0 ? "" : " " + seconds % 60 + " saniye") : seconds + " saniye";
    }

    @Transactional
    public void sendVerification(Long parentId) {
        Parent parent = parents.findById(parentId).orElseThrow();
        if (parent.isEmailVerified()) {
            return;
        }
        String raw = issue(parent, AccountToken.Type.EMAIL_VERIFICATION, VERIFY_TTL);
        email.send(parent.getEmail(), "Masal Dünyası: e-posta adresinizi doğrulayın",
                "Merhaba " + parent.getFirstName() + ",\n\nHesabınızı doğrulamak için bağlantıyı açın:\n"
                        + baseUrl + "/verify-email?token=" + raw + "\n\nBağlantı 24 saat geçerlidir.");
    }

    @Transactional
    public void verifyEmail(String raw) {
        AccountToken token = consume(raw, AccountToken.Type.EMAIL_VERIFICATION);
        token.getParent().setEmailVerified(true);
    }

    /** E-postanın kayıtlı olup olmadığı dışarıya belli edilmez: arama ve gönderim arka planda yapılır, yanıt hep aynı sürede döner. */
    public void requestPasswordReset(String emailAddress) {
        queue.submit(() -> newTransaction.executeWithoutResult(status -> sendPasswordReset(emailAddress)));
    }

    /** Hatalı denemeyle kilitlenen hesabın sahibine haber verir; parolayı sıfırlamak kilidi kaldırır. */
    @EventListener
    public void onLocked(ParentLockedEvent event) {
        queue.submit(() -> newTransaction.executeWithoutResult(status -> parents.findByEmail(event.email().trim().toLowerCase(Locale.ROOT))
                .filter(Parent::isActive)
                .filter(parent -> lockMails.tryAcquire(parent.getId().toString()))
                .ifPresent(parent -> {
                    // Ebeveynin kendi istediği sıfırlama bağlantısı geçerli kalsın diye eskiler iptal edilmez
                    String raw = create(parent, AccountToken.Type.PASSWORD_RESET, RESET_TTL);
                    email.send(parent.getEmail(), "Masal Dünyası: hesabınız geçici olarak kilitlendi",
                            "Merhaba " + parent.getFirstName() + ",\n\nHesabınızda art arda hatalı parola denemesi yapıldı. Güvenliğiniz için "
                                    + "parola girişi 15 dakika boyunca kapalı.\n\nDenemeleri siz yaptıysanız bekleyebilir ya da parolanızı hemen "
                                    + "sıfırlayabilirsiniz; sıfırlama kilidi kaldırır:\n" + baseUrl + "/reset-password?token=" + raw
                                    + "\n\nBağlantı 1 saat geçerlidir. Denemeleri siz yapmadıysanız parolanız değişmedi; başka sitelerde de "
                                    + "kullandığınız bir parolaysa değiştirmenizi öneririz.");
                })));
    }

    private void sendPasswordReset(String emailAddress) {
        parents.findByEmail(emailAddress.trim().toLowerCase(Locale.ROOT))
                .filter(Parent::isActive)
                .ifPresent(parent -> {
                    String raw = issue(parent, AccountToken.Type.PASSWORD_RESET, RESET_TTL);
                    try {
                        email.send(parent.getEmail(), "Masal Dünyası: parola sıfırlama",
                                "Parolanızı sıfırlamak için bağlantıyı açın:\n" + baseUrl + "/reset-password?token=" + raw
                                        + "\n\nBağlantı 1 saat geçerlidir. Bu isteği siz yapmadıysanız e-postayı yok sayın.");
                    } catch (EmailDeliveryException e) {
                        // Yanıt değişmez; aksi hâlde hesabın kayıtlı olduğu anlaşılırdı.
                        log.warn("Parola sıfırlama e-postası gönderilemedi (parentId={})", parent.getId());
                    }
                });
    }

    /**
     * Yönetici panelinden parola sıfırlama bağlantısı gönderir. Ebeveynin kendi isteğinden farkı: hesap yoksa,
     * askıdaysa ya da e-posta gönderilemezse yöneticiye açıkça söylenir.
     */
    @Transactional
    public void sendPasswordResetFor(Long parentId) {
        Parent parent = parents.findById(parentId).orElseThrow(() -> new com.kidstory.backend.exception.NotFoundException("Ebeveyn bulunamadı"));
        if (!parent.isActive()) {
            throw new com.kidstory.backend.exception.ConflictException("Hesap askıda; önce hesabı yeniden açın");
        }
        String raw = issue(parent, AccountToken.Type.PASSWORD_RESET, RESET_TTL);
        email.send(parent.getEmail(), "Masal Dünyası: parola sıfırlama",
                "Merhaba " + parent.getFirstName() + ",\n\nDestek ekibimiz isteğiniz üzerine parola sıfırlama bağlantısı gönderdi:\n"
                        + baseUrl + "/reset-password?token=" + raw + "\n\nBağlantı 1 saat geçerlidir. Bu isteği siz yapmadıysanız e-postayı yok sayın.");
    }

    /** Başarılı sıfırlamada bütün oturumlar (web ve mobil) kapatılır ve giriş kilidi kaldırılır. */
    @Transactional
    public void resetPassword(String raw, String newPassword) {
        Parent parent = consume(raw, AccountToken.Type.PASSWORD_RESET).getParent();
        parent.setPasswordHash(passwordEncoder.encode(newPassword));
        parent.setPasswordSet(true);
        parents.flush();
        refreshTokens.revokeAll(parent.getId());
        loginAttempts.resetParent(parent.getEmail());
    }

    @Transactional(readOnly = true)
    public boolean isResetTokenUsable(String raw) {
        return raw != null && tokens.findByTokenHashAndTokenType(SecureTokens.hash(raw), AccountToken.Type.PASSWORD_RESET)
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(Instant.now()))
                .isPresent();
    }

    private String issue(Parent parent, AccountToken.Type type, Duration ttl) {
        tokens.invalidateOpen(parent.getId(), type, Instant.now());
        return create(parent, type, ttl);
    }

    private String create(Parent parent, AccountToken.Type type, Duration ttl) {
        String raw = SecureTokens.generate();
        AccountToken token = new AccountToken();
        token.setParent(parent);
        token.setTokenType(type);
        token.setTokenHash(SecureTokens.hash(raw));
        token.setExpiresAt(Instant.now().plus(ttl));
        tokens.save(token);
        return raw;
    }

    private AccountToken consume(String raw, AccountToken.Type type) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidTokenException();
        }
        AccountToken token = tokens.findByTokenHashAndTokenType(SecureTokens.hash(raw), type)
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(InvalidTokenException::new);
        token.setUsedAt(Instant.now());
        return token;
    }
}

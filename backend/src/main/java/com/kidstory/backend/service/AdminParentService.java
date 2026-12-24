package com.kidstory.backend.service;

import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.ParentRepository;
import com.kidstory.backend.security.LoginAttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

/**
 * Yönetim panelinde tek bir ebeveyn hesabı: ayrıntılar ve destek işlemleri. Her değişiklik denetim kaydı bırakır.
 * Kalıcı silme yalnızca süper yöneticiye açıktır (SecurityConfig ve controller); diğer işlemleri her yönetici yapabilir.
 */
@Service
@RequiredArgsConstructor
public class AdminParentService {

    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

    private final JdbcTemplate jdbc;
    private final ParentRepository parents;
    private final AdminAuditService audit;
    private final AccountService accounts;
    private final ProfileService profiles;
    private final BillingService billing;
    private final PaymentOrderService orders;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptService loginAttempts;

    public record Detail(long id, String firstName, String lastName, String email, boolean verified, boolean active,
                         LocalDateTime createdAt, LocalDateTime lastLoginAt, int storyCredits, int interactiveCredits,
                         int creditDebt, boolean loginLocked, long openSessions) {
        public String name() {
            return firstName + " " + lastName;
        }
    }

    public record ChildRow(long id, String name, int age, boolean active, long stories) {}

    public record StoryRow(long id, String title, String status, String moderation, String childName, LocalDateTime createdAt,
                           boolean published) {}

    public record CreditRow(String type, int amount, String description, LocalDateTime at) {}

    // ---------- Okuma ----------

    @Transactional(readOnly = true)
    public Detail detail(long parentId) {
        return jdbc.query("""
                        SELECT p.id, p.first_name, p.last_name, p.email, p.is_email_verified, p.is_active, p.created_at, p.last_login_at,
                               coalesce(w.story_credit_balance, 0) AS credits, coalesce(w.interactive_credit_balance, 0) AS interactive,
                               coalesce(w.story_credit_debt, 0) AS debt,
                               (SELECT count(*) FROM refresh_tokens t WHERE t.parent_id = p.id AND t.revoked_at IS NULL
                                       AND t.expires_at > now()) AS sessions
                        FROM parents p LEFT JOIN credit_wallets w ON w.parent_id = p.id WHERE p.id = ?""",
                (r, i) -> new Detail(r.getLong("id"), r.getString("first_name"), r.getString("last_name"), r.getString("email"),
                        r.getBoolean("is_email_verified"), r.getBoolean("is_active"), time(r.getTimestamp("created_at")),
                        time(r.getTimestamp("last_login_at")), r.getInt("credits"), r.getInt("interactive"), r.getInt("debt"),
                        loginAttempts.isLocked(LoginAttemptService.PARENT, r.getString("email")), r.getLong("sessions")),
                parentId).stream().findFirst().orElseThrow(() -> new NotFoundException("Ebeveyn bulunamadı"));
    }

    @Transactional(readOnly = true)
    public List<ChildRow> children(long parentId) {
        return jdbc.query("""
                        SELECT c.id, c.name, c.age, c.is_active, (SELECT count(*) FROM stories s WHERE s.child_id = c.id) AS stories
                        FROM child_profiles c WHERE c.parent_id = ? ORDER BY c.created_at""",
                (r, i) -> new ChildRow(r.getLong("id"), r.getString("name"), r.getInt("age"), r.getBoolean("is_active"),
                        r.getLong("stories")), parentId);
    }

    @Transactional(readOnly = true)
    public List<StoryRow> stories(long parentId, int limit) {
        return jdbc.query("""
                        SELECT s.id, s.title, s.status, s.moderation_status, coalesce(c.name, s.child_name) AS child_name, s.created_at, s.published_at
                        FROM stories s LEFT JOIN child_profiles c ON c.id = s.child_id
                        WHERE s.parent_id = ? ORDER BY s.created_at DESC LIMIT ?""",
                (r, i) -> new StoryRow(r.getLong("id"), r.getString("title"), r.getString("status"), r.getString("moderation_status"),
                        r.getString("child_name"), time(r.getTimestamp("created_at")), r.getTimestamp("published_at") != null),
                parentId, limit);
    }

    @Transactional(readOnly = true)
    public List<CreditRow> credits(long parentId, int limit) {
        return jdbc.query("""
                        SELECT t.transaction_type, t.story_credit_amount, t.description, t.created_at
                        FROM credit_transactions t JOIN credit_wallets w ON w.id = t.wallet_id
                        WHERE w.parent_id = ? ORDER BY t.created_at DESC, t.id DESC LIMIT ?""",
                (r, i) -> new CreditRow(r.getString(1), r.getInt(2), r.getString(3), time(r.getTimestamp(4))), parentId, limit);
    }

    public record PurchaseRow(String name, int credits, String amount, String status, String orderNo, LocalDateTime at) {}

    /** Satın alınan paketler ve sonuçlanmamış siparişler, en yeni başta. */
    @Transactional(readOnly = true)
    public List<PurchaseRow> purchases(long parentId) {
        return orders.history(parentId).stream().map(o -> new PurchaseRow(o.packageName(), o.storyCredits(), o.amount(), o.statusLabel(),
                o.orderNo(), LocalDateTime.ofInstant(o.createdAt(), ISTANBUL))).toList();
    }

    @Transactional(readOnly = true)
    public List<AdminAuditService.AuditRow> audits(long parentId, int limit) {
        return jdbc.query("""
                        SELECT a.username, l.action, l.target_entity, l.target_id, l.details, l.created_at
                        FROM admin_audit_logs l JOIN admins a ON a.id = l.admin_id
                        WHERE l.target_entity = 'parent' AND l.target_id = ? ORDER BY l.created_at DESC LIMIT ?""",
                (r, i) -> new AdminAuditService.AuditRow(r.getString(1), r.getString(2), r.getString(3), (Long) r.getObject(4),
                        r.getString(5), time(r.getTimestamp(6))), parentId, limit);
    }

    // ---------- Destek işlemleri (her yönetici) ----------

    /** E-postayı elle doğrular (ör. doğrulama postası ulaşmadıysa ve ebeveyn kimliği başka yoldan teyit edildiyse). */
    @Transactional
    public void verifyEmail(long adminId, long parentId, String ip) {
        Parent parent = parent(parentId);
        if (parent.isEmailVerified()) {
            throw new ConflictException("E-posta zaten doğrulanmış");
        }
        parent.setEmailVerified(true);
        audit.record(adminId, "PARENT_EMAIL_VERIFIED", "parent", parentId, parent.getEmail() + " (elle doğrulandı)", ip);
    }

    /** Doğrulama bağlantısını yeniden gönderir; eski bağlantılar geçersiz olur. */
    @Transactional
    public void resendVerification(long adminId, long parentId, String ip) {
        Parent parent = parent(parentId);
        if (parent.isEmailVerified()) {
            throw new ConflictException("E-posta zaten doğrulanmış");
        }
        accounts.sendVerification(parentId);
        audit.record(adminId, "PARENT_VERIFICATION_SENT", "parent", parentId, parent.getEmail(), ip);
    }

    /** Parola sıfırlama bağlantısı gönderir. Yönetici parolayı görmez ve belirlemez. */
    @Transactional
    public void sendPasswordReset(long adminId, long parentId, String ip) {
        Parent parent = parent(parentId);
        accounts.sendPasswordResetFor(parentId);
        audit.record(adminId, "PARENT_PASSWORD_RESET_SENT", "parent", parentId, parent.getEmail(), ip);
    }

    /** Art arda hatalı girişten doğan geçici giriş kilidini kaldırır. */
    @Transactional
    public void unlockLogin(long adminId, long parentId, String ip) {
        Parent parent = parent(parentId);
        loginAttempts.resetParent(parent.getEmail());
        audit.record(adminId, "PARENT_LOGIN_UNLOCKED", "parent", parentId, parent.getEmail(), ip);
    }

    /** Bütün web ve mobil oturumları kapatır (telefon kaybolduysa ya da hesap ele geçirildiyse). Ebeveyn yeniden giriş yapar. */
    @Transactional
    public void signOutEverywhere(long adminId, long parentId, String ip) {
        Parent parent = parent(parentId);
        refreshTokens.revokeAll(parentId);
        audit.record(adminId, "PARENT_SESSIONS_REVOKED", "parent", parentId, parent.getEmail(), ip);
    }

    /** Masal kredisi düşer; bakiye eksiye inmez. Gerekçe zorunludur ve cüzdan geçmişine yazılır. */
    @Transactional
    public void removeCredits(long adminId, long parentId, int amount, String reason, String ip) {
        if (amount < 1 || amount > AdminService.MAX_CREDIT_GRANT) {
            throw new FieldValidationException("amount", "1 ile " + AdminService.MAX_CREDIT_GRANT + " arasında bir kredi girin");
        }
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) {
            throw new FieldValidationException("reason", "Kredi düşmek için gerekçe yazın");
        }
        why = why.substring(0, Math.min(200, why.length()));
        parent(parentId);
        billing.removeStoryCredits(parentId, amount, "Yönetici tarafından düşüldü: " + why);
        audit.record(adminId, "PARENT_CREDITS_REMOVED", "parent", parentId, "-" + amount + " masal kredisi (" + why + ")", ip);
    }

    // ---------- Kalıcı silme (yalnızca süper yönetici) ----------

    /**
     * Hesabı, ebeveynin kendi silme isteğiyle aynı kurallarla kalıcı olarak siler (ProfileService.purge).
     * Yanlışlıkla silmeye karşı hesabın e-posta adresi aynen yazılmalıdır. Denetim kaydında e-posta tutulmaz.
     */
    @Transactional
    public void delete(long adminId, long parentId, String confirmEmail, String ip) {
        Parent parent = parent(parentId);
        String typed = confirmEmail == null ? "" : confirmEmail.strip().toLowerCase(Locale.ROOT);
        if (!typed.equals(parent.getEmail().toLowerCase(Locale.ROOT))) {
            throw new FieldValidationException("confirmEmail", "Onay için hesabın e-posta adresini aynen yazın");
        }
        profiles.purge(parentId);
        audit.record(adminId, "PARENT_DELETED", "parent", parentId, "[silinmiş hesap] yönetici tarafından silindi", ip);
    }

    private Parent parent(long parentId) {
        return parents.findById(parentId).orElseThrow(() -> new NotFoundException("Ebeveyn bulunamadı"));
    }

    private static LocalDateTime time(Timestamp t) {
        return t == null ? null : LocalDateTime.ofInstant(t.toInstant(), ISTANBUL);
    }
}

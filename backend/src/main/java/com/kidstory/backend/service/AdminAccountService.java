package com.kidstory.backend.service;

import com.kidstory.backend.dto.PasswordBytes;
import com.kidstory.backend.entity.Admin;
import com.kidstory.backend.entity.Role;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.AdminRepository;
import com.kidstory.backend.repository.RoleRepository;
import com.kidstory.backend.security.LoginAttemptService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Yönetici hesapları (yalnızca süper yönetici): oluşturma, askıya alma, rol ve parola. */
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    private final JdbcTemplate jdbc;
    private final AdminRepository admins;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttempts;
    private final AdminAuditService audit;

    public record AdminRow(long id, String username, String email, String fullName, String role, boolean active, LocalDateTime lastLoginAt) {}

    public record NewAdmin(String username, String email, String fullName, String password, String role) {}

    @Transactional(readOnly = true)
    public List<AdminRow> admins() {
        return jdbc.query("""
                SELECT a.id, a.username, a.email, a.full_name, r.name AS role, a.is_active, a.last_login_at
                FROM admins a JOIN roles r ON r.id = a.role_id ORDER BY a.created_at""",
                (r, i) -> new AdminRow(r.getLong("id"), r.getString("username"), r.getString("email"), r.getString("full_name"),
                        r.getString("role"), r.getBoolean("is_active"), AdminService.instant(r.getTimestamp("last_login_at"))));
    }

    @Transactional
    public void createAdmin(long adminId, NewAdmin form, String ip) {
        String username = form.username().trim();
        String email = form.email().trim().toLowerCase(Locale.ROOT);
        if (!Role.ADMIN.equals(form.role()) && !Role.SUPER_ADMIN.equals(form.role())) {
            throw new FieldValidationException("role", "Geçersiz rol");
        }
        if (admins.existsByUsernameIgnoreCase(username)) {
            throw new FieldValidationException("username", "Bu kullanıcı adı kullanılıyor");
        }
        if (admins.existsByEmailIgnoreCase(email)) {
            throw new FieldValidationException("email", "Bu e-posta kullanılıyor");
        }
        Admin admin = new Admin();
        admin.setUsername(username);
        admin.setEmail(email);
        admin.setFullName(form.fullName().trim());
        admin.setPasswordHash(passwordEncoder.encode(form.password()));
        admin.setRole(roles.findByName(form.role()).orElseThrow());
        admins.save(admin);
        audit.record(adminId, "ADMIN_CREATED", "admin", admin.getId(), username + " (" + form.role() + ")", ip);
    }

    @Transactional
    public void setAdminActive(long adminId, long targetId, boolean active, String ip) {
        if (adminId == targetId) {
            throw new ConflictException("Kendi hesabınızı askıya alamazsınız");
        }
        Admin admin = admins.findById(targetId).orElseThrow(() -> new NotFoundException("Yönetici bulunamadı"));
        if (!active && admin.isActive() && Role.SUPER_ADMIN.equals(admin.getRole().getName()) && activeSuperAdmins() <= 1) {
            throw new ConflictException("Son etkin süper yönetici askıya alınamaz");
        }
        admin.setActive(active);
        audit.record(adminId, active ? "ADMIN_ACTIVATED" : "ADMIN_SUSPENDED", "admin", targetId, admin.getUsername(), ip);
    }

    /**
     * Yöneticinin rolünü değiştirir. Kendi rolünüzü değiştiremezsiniz; son etkin süper yönetici de yöneticiye indirilemez,
     * böylece panelde ayarları yönetecek kimse kalmaması önlenir.
     */
    @Transactional
    public void setAdminRole(long adminId, long targetId, String role, String ip) {
        if (!Role.ADMIN.equals(role) && !Role.SUPER_ADMIN.equals(role)) {
            throw new FieldValidationException("role", "Geçersiz rol");
        }
        if (adminId == targetId) {
            throw new ConflictException("Kendi rolünüzü değiştiremezsiniz");
        }
        Admin admin = admins.findById(targetId).orElseThrow(() -> new NotFoundException("Yönetici bulunamadı"));
        if (role.equals(admin.getRole().getName())) {
            return;
        }
        if (Role.SUPER_ADMIN.equals(admin.getRole().getName()) && admin.isActive() && activeSuperAdmins() <= 1) {
            throw new ConflictException("Son etkin süper yönetici yöneticiye indirilemez");
        }
        admin.setRole(roles.findByName(role).orElseThrow());
        audit.record(adminId, "ADMIN_ROLE_CHANGED", "admin", targetId, admin.getUsername() + " → " + role, ip);
    }

    /** Başka bir yöneticinin parolasını yeniler (parolasını unuttuysa). Giriş kilidi de kaldırılır. Parola kayda yazılmaz. */
    @Transactional
    public void resetAdminPassword(long adminId, long targetId, String password, String ip) {
        if (adminId == targetId) {
            throw new ConflictException("Kendi parolanızı buradan değiştiremezsiniz");
        }
        if (password == null || password.length() < 10 || password.length() > 72) {
            throw new FieldValidationException("password", "Parola 10 ile 72 karakter arasında olmalıdır");
        }
        if (!PasswordBytes.Validator.fits(password)) {
            throw new FieldValidationException("password", PasswordBytes.MESSAGE);
        }
        Admin admin = admins.findById(targetId).orElseThrow(() -> new NotFoundException("Yönetici bulunamadı"));
        admin.setPasswordHash(passwordEncoder.encode(password));
        loginAttempts.reset("admin", admin.getUsername());
        audit.record(adminId, "ADMIN_PASSWORD_RESET", "admin", targetId, admin.getUsername(), ip);
    }

    private long activeSuperAdmins() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM admins a JOIN roles r ON r.id = a.role_id WHERE a.is_active AND r.name = '"
                + Role.SUPER_ADMIN + "'", Long.class);
        return n == null ? 0 : n;
    }
}

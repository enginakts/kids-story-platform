package com.kidstory.backend.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Son giriş zamanını yazar ve açık oturumdaki ebeveynin hâlâ etkin olup olmadığını söyler. */
@Service
public class AccountActivityService {

    private final JdbcTemplate jdbc;

    public AccountActivityService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void recordLogin(String realm, long id) {
        String table = "admin".equals(realm) ? "admins" : "parents";
        jdbc.update("UPDATE " + table + " SET last_login_at = now() WHERE id = ?", id);
    }

    /** Etkin yöneticinin güncel rolü; yönetici silinmiş ya da askıdaysa null. */
    public String activeAdminRole(long adminId) {
        return jdbc.query("SELECT r.name FROM admins a JOIN roles r ON r.id = a.role_id WHERE a.id = ? AND a.is_active",
                rs -> rs.next() ? rs.getString(1) : null, adminId);
    }

    /** Etkin ebeveynin güncel oturum sürümü; hesap silinmiş ya da askıdaysa null. */
    public Integer activeParentSession(long parentId) {
        return jdbc.query("SELECT session_version FROM parents WHERE id = ? AND is_active",
                rs -> rs.next() ? rs.getInt(1) : null, parentId);
    }
}

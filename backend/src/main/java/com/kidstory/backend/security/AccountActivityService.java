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

    public boolean parentActive(long parentId) {
        Boolean active = jdbc.query("SELECT is_active FROM parents WHERE id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE, parentId);
        return Boolean.TRUE.equals(active);
    }
}

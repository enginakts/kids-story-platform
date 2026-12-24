package com.kidstory.backend.service;

import com.kidstory.backend.entity.AdminAuditLog;
import com.kidstory.backend.repository.AdminAuditLogRepository;
import com.kidstory.backend.repository.AdminRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Yönetici işlemlerinin kaydı (admin_audit_logs): kim, ne, hangi kayıt, hangi IP. */
@Service
@RequiredArgsConstructor
public class AdminAuditService {

    private final JdbcTemplate jdbc;
    private final AdminRepository admins;
    private final AdminAuditLogRepository audits;

    public record AuditRow(String admin, String action, String target, Long targetId, String details, LocalDateTime at) {}

    @Transactional(readOnly = true)
    public List<AuditRow> recentAudits(int limit) {
        return jdbc.query("""
                SELECT a.username, l.action, l.target_entity, l.target_id, l.details, l.created_at
                FROM admin_audit_logs l JOIN admins a ON a.id = l.admin_id ORDER BY l.created_at DESC LIMIT ?""",
                (r, i) -> new AuditRow(r.getString(1), r.getString(2), r.getString(3), (Long) r.getObject(4), r.getString(5),
                        AdminService.instant(r.getTimestamp(6))), limit);
    }

    void record(long adminId, String action, String target, Long targetId, String details, String ip) {
        AdminAuditLog log = new AdminAuditLog();
        log.setAdmin(admins.getReferenceById(adminId));
        log.setAction(action);
        log.setTargetEntity(target);
        log.setTargetId(targetId);
        log.setDetails(details);
        log.setIpAddress(ip == null ? null : ip.substring(0, Math.min(45, ip.length())));
        audits.save(log);
    }
}

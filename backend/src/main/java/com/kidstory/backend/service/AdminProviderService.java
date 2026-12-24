package com.kidstory.backend.service;

import com.kidstory.backend.entity.AiProviderConfig;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.AiProviderConfigRepository;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Yapay zekâ sağlayıcılarının ayarları (yalnızca süper yönetici): açma/kapama, öncelik, limit ve ücretler. */
@Service
@RequiredArgsConstructor
public class AdminProviderService {

    private final JdbcTemplate jdbc;
    private final AiProviderConfigRepository providers;
    private final AdminAuditService audit;

    public record ProviderRow(long id, String type, String name, String model, boolean active, int priority, int timeoutMs) {}

    @Transactional(readOnly = true)
    public List<ProviderRow> providers() {
        return jdbc.query("""
                SELECT id, provider_type, provider_name, active_model_name, is_active, priority, timeout_ms
                FROM ai_providers_config ORDER BY provider_type, priority, provider_name""",
                (r, i) -> new ProviderRow(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getBoolean(5), r.getInt(6), r.getInt(7)));
    }

    @Transactional
    public void updateProvider(long adminId, long providerId, boolean active, int priority, String ip) {
        if (priority < 1 || priority > 100) {
            throw new FieldValidationException("priority", "Öncelik 1 ile 100 arasında olmalıdır");
        }
        AiProviderConfig provider = providers.findById(providerId).orElseThrow(() -> new NotFoundException("Sağlayıcı bulunamadı"));
        provider.setActive(active);
        provider.setPriority(priority);
        audit.record(adminId, "PROVIDER_UPDATED", "ai_provider", providerId,
                provider.getProviderType() + "/" + provider.getProviderName() + " " + (active ? "açık" : "kapalı") + ", öncelik " + priority, ip);
    }

    /** Kullanım raporu (V14): günlük/aylık çağrı limiti (boş = bilinmiyor) ve tahmini ücretler (USD). */
    @Transactional
    public void updateProviderLimits(long adminId, long providerId, Integer dailyLimit, Integer monthlyLimit,
                                     BigDecimal costPerCall, BigDecimal costPer1kTokens, String ip) {
        if (dailyLimit != null && (dailyLimit < 1 || dailyLimit > 10_000_000)) {
            throw new FieldValidationException("dailyLimit", "Günlük limit 1 ile 10.000.000 arasında olmalı ya da boş bırakılmalıdır");
        }
        if (monthlyLimit != null && (monthlyLimit < 1 || monthlyLimit > 100_000_000)) {
            throw new FieldValidationException("monthlyLimit", "Aylık limit 1 ile 100.000.000 arasında olmalı ya da boş bırakılmalıdır");
        }
        BigDecimal perCall = costPerCall == null ? BigDecimal.ZERO : costPerCall;
        BigDecimal per1k = costPer1kTokens == null ? BigDecimal.ZERO : costPer1kTokens;
        if (perCall.signum() < 0 || per1k.signum() < 0 || perCall.compareTo(BigDecimal.valueOf(1000)) > 0
                || per1k.compareTo(BigDecimal.valueOf(99)) > 0) {
            throw new FieldValidationException("costPerCall", "Ücretler 0 veya pozitif olmalıdır (çağrı başı en fazla 1000, 1K token için en fazla 99)");
        }
        AiProviderConfig provider = providers.findById(providerId).orElseThrow(() -> new NotFoundException("Sağlayıcı bulunamadı"));
        provider.setDailyLimit(dailyLimit);
        provider.setMonthlyLimit(monthlyLimit);
        provider.setCostPerCall(perCall);
        provider.setCostPer1kTokens(per1k);
        audit.record(adminId, "PROVIDER_LIMITS", "ai_provider", providerId, provider.getProviderType() + "/" + provider.getProviderName()
                + " günlük " + (dailyLimit == null ? "-" : dailyLimit) + ", aylık " + (monthlyLimit == null ? "-" : monthlyLimit)
                + ", çağrı başı $" + perCall.toPlainString() + ", 1K token $" + per1k.toPlainString(), ip);
    }
}

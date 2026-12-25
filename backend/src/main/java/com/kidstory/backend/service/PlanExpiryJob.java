package com.kidstory.backend.service;

import com.kidstory.backend.repository.CreditWalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/** Süresi biten planların kullanılmamış kredilerini siler. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlanExpiryJob {

    private final CreditWalletRepository wallets;
    private final BillingService billing;

    @Value("${app.stories.cleanup-enabled:true}")
    private boolean enabled;

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
    public void scheduled() {
        if (enabled) {
            runOnce();
        }
    }

    /** Testler doğrudan çağırır. */
    public void runOnce() {
        List<Long> parents = wallets.parentsWithExpiredPlan(Instant.now());
        for (Long parentId : parents) {
            try {
                billing.expirePlanCredits(parentId);
            } catch (RuntimeException e) {
                log.warn("Süresi biten plan kredisi silinemedi, yeniden denenecek (ebeveyn={}): {}", parentId, e.toString());
            }
        }
    }
}

package com.kidstory.backend.repository;

import com.kidstory.backend.entity.CreditWallet;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CreditWalletRepository extends JpaRepository<CreditWallet, Long> {

    Optional<CreditWallet> findByParentId(Long parentId);

    /** Plan kredisi kalan ama geçerli planı olmayan hesaplar. */
    @Query("SELECT w.parent.id FROM CreditWallet w WHERE w.planCreditBalance > 0 AND NOT EXISTS (SELECT o.id FROM PaymentOrder o "
            + "WHERE o.parent.id = w.parent.id AND o.status = com.kidstory.backend.entity.PaymentOrder.Status.PAID AND o.validUntil > :now)")
    List<Long> parentsWithExpiredPlan(Instant now);

    /** Ödeme işlenirken cüzdan kilitlenir: aynı anda masal harcansa da alınan ödemenin kredisi çakışmayla kaybolmaz. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM CreditWallet w WHERE w.parent.id = :parentId")
    Optional<CreditWallet> findForUpdate(Long parentId);
}

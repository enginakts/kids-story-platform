package com.kidstory.backend.repository;

import com.kidstory.backend.entity.CreditWallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface CreditWalletRepository extends JpaRepository<CreditWallet, Long> {

    Optional<CreditWallet> findByParentId(Long parentId);

    /** Ödeme işlenirken cüzdan kilitlenir: aynı anda masal harcansa da alınan ödemenin kredisi çakışmayla kaybolmaz. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM CreditWallet w WHERE w.parent.id = :parentId")
    Optional<CreditWallet> findForUpdate(Long parentId);
}

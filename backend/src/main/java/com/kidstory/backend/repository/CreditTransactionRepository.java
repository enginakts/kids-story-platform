package com.kidstory.backend.repository;

import com.kidstory.backend.entity.CreditTransaction;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CreditTransactionRepository extends JpaRepository<CreditTransaction, Long> {

    Optional<CreditTransaction> findFirstByStoryIdAndTransactionTypeOrderByIdDesc(Long storyId, CreditTransaction.Type type);

    /** Verilen andan beri süresi dolduğu için silinen kredi (artı sayı). */
    @Query("SELECT coalesce(-sum(t.storyCreditAmount), 0) FROM CreditTransaction t WHERE t.wallet.id = :walletId "
            + "AND t.transactionType = com.kidstory.backend.entity.CreditTransaction.Type.EXPIRY AND t.createdAt >= :since")
    long expiredSince(Long walletId, Instant since);
}

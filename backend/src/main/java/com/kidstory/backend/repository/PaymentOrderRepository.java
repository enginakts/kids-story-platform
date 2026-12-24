package com.kidstory.backend.repository;

import com.kidstory.backend.entity.PaymentOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, Long> {

    /** Siparişi kilitler: aynı ödemenin callback'i ve webhook'u aynı anda gelirse biri diğerini bekler. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM PaymentOrder o WHERE o.orderNo = :orderNo")
    Optional<PaymentOrder> findForUpdate(String orderNo);

    /** Ödenmiş paketlerin en yüksek çocuk sınırı; hiç satın alma yoksa null. */
    @Query("SELECT max(i.creditPackage.maxChildProfiles) FROM PaymentOrder o JOIN o.items i WHERE o.parent.id = :parentId "
            + "AND o.status = com.kidstory.backend.entity.PaymentOrder.Status.PAID")
    Integer paidChildLimit(Long parentId);

    boolean existsByChannelAndProviderPaymentIdAndIdNot(PaymentOrder.Channel channel, String providerPaymentId, Long id);

    Optional<PaymentOrder> findByProviderToken(String token);

    @EntityGraph(attributePaths = "items")
    Optional<PaymentOrder> findByOrderNo(String orderNo);

    @EntityGraph(attributePaths = "items")
    List<PaymentOrder> findByParentIdOrderByCreatedAtDesc(Long parentId);

    long countByParentIdAndCreatedAtAfter(Long parentId, Instant after);

    /** En yeniler önce: uzun süredir takılı siparişler yenilerin yoklanmasını geciktirmez. */
    List<PaymentOrder> findByStatusAndCreatedAtBeforeOrderByCreatedAtDesc(PaymentOrder.Status status, Instant before, Limit limit);
}

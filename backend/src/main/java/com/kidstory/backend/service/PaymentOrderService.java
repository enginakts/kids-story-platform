package com.kidstory.backend.service;

import com.kidstory.backend.dto.PaymentResponses;
import com.kidstory.backend.entity.CreditPackage;
import com.kidstory.backend.entity.PaymentEvent;
import com.kidstory.backend.entity.PaymentOrder;
import com.kidstory.backend.entity.PaymentOrder.Status;
import com.kidstory.backend.entity.PaymentOrderItem;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.CreditPackageRepository;
import com.kidstory.backend.repository.ParentRepository;
import com.kidstory.backend.repository.PaymentEventRepository;
import com.kidstory.backend.repository.PaymentOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Siparişin yaşam döngüsü; bütün ödeme kanalları (iyzico, Google Play, Apple) buradan geçer.
 * Bu sınıf sağlayıcıyla konuşmaz: complete/fail/refund yalnızca sonucu sağlayıcıdan sunucu tarafında doğrulayan kod
 * tarafından çağrılır, istemciden gelen bilgiyle çağrılmaz. Aynı sonucun tekrar bildirilmesi krediyi değiştirmez.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentOrderService {

    private final PaymentOrderRepository orders;
    private final PaymentEventRepository events;
    private final CreditPackageRepository packages;
    private final ParentRepository parents;
    private final BillingService billing;

    /** Sağlayıcıdan doğrulanmış ödeme. */
    public record VerifiedPayment(String providerPaymentId, int amountKurus, String currency) {
        public VerifiedPayment {
            if (providerPaymentId == null || providerPaymentId.isBlank()) {
                throw new IllegalArgumentException("Ödeme kimliği boş olamaz");
            }
        }
    }

    public enum Completion {
        /** Kredi şimdi verildi. */
        CREDITED,
        /** Sipariş daha önce işlenmişti; bir şey değişmedi. */
        ALREADY_PROCESSED,
        /** Kredi verilmedi; olay günlüğüne yazıldı, yönetici incelemeli. */
        NEEDS_REVIEW
    }

    /** Fiyat ve kredi paketten alınıp siparişe dondurulur; istemci tutar gönderemez. */
    @Transactional
    public PaymentOrder create(Long parentId, String packageCode, PaymentOrder.Channel channel) {
        CreditPackage pack = packages.findByCodeAndActiveTrue(packageCode)
                .orElseThrow(() -> new NotFoundException("Paket bulunamadı"));
        PaymentOrder order = new PaymentOrder();
        order.setOrderNo(newOrderNo());
        order.setParent(parents.findById(parentId).orElseThrow(() -> new NotFoundException("Hesap bulunamadı")));
        order.setChannel(channel);
        order.setAmountKurus(pack.getPriceKurus());
        order.setCurrency(pack.getCurrency());

        PaymentOrderItem item = new PaymentOrderItem();
        item.setOrder(order);
        item.setCreditPackage(pack);
        item.setName(pack.getName());
        item.setStoryCredits(pack.getStoryCredits());
        item.setUnitPriceKurus(pack.getPriceKurus());
        item.setValidityMonths(pack.getValidityMonths());
        order.getItems().add(item);

        orders.save(order);
        event(order, PaymentEvent.Type.CREATED, pack.getCode());
        return order;
    }

    /**
     * Ödemeyi siparişe işler ve krediyi aynı veritabanı işleminde yazar. Süresi dolmuş ya da başarısız görünen siparişe
     * geç gelen ödeme de geçerlidir: para alındıysa kredi verilir.
     */
    @Transactional
    public Completion complete(String orderNo, VerifiedPayment payment) {
        PaymentOrder order = locked(orderNo);
        String paymentId = payment.providerPaymentId();

        if (order.getStatus() == Status.PAID || order.getStatus() == Status.REFUNDED) {
            if (paymentId.equals(order.getProviderPaymentId())) {
                return Completion.ALREADY_PROCESSED;
            }
            return review(order, PaymentEvent.Type.DUPLICATE_PAYMENT, "İkinci ödeme: " + paymentId);
        }
        if (orders.existsByChannelAndProviderPaymentIdAndIdNot(order.getChannel(), paymentId, order.getId())) {
            return review(order, PaymentEvent.Type.PAYMENT_REUSED, "Ödeme: " + paymentId);
        }
        if (payment.amountKurus() != order.getAmountKurus() || !order.getCurrency().equals(payment.currency())) {
            return review(order, PaymentEvent.Type.AMOUNT_MISMATCH, "Ödeme: " + paymentId + ", gelen: "
                    + payment.amountKurus() + " kuruş " + payment.currency());
        }

        order.setStatus(Status.PAID);
        order.setProviderPaymentId(paymentId);
        order.setPaidAt(Instant.now());
        order.setValidUntil(BillingService.validUntil(order));
        event(order, PaymentEvent.Type.PAID, "Ödeme: " + paymentId);
        if (order.getParent() == null) {
            return review(order, PaymentEvent.Type.ACCOUNT_MISSING, "Hesap silinmiş, kredi verilemedi");
        }
        billing.addPurchasedCredits(order);
        return Completion.CREDITED;
    }

    /** Ödeme reddedildi ya da iptal edildi. Yalnızca bekleyen siparişi etkiler; ödenmiş siparişi geri almaz. */
    @Transactional
    public void fail(String orderNo, String reason) {
        PaymentOrder order = locked(orderNo);
        if (order.getStatus() == Status.PENDING) {
            order.setStatus(Status.FAILED);
            event(order, PaymentEvent.Type.FAILED, reason);
        }
    }

    /** Ödeme sayfası açıldı; belirteç siparişe yazılır. */
    @Transactional
    public void attachToken(String orderNo, String token) {
        locked(orderNo).setProviderToken(token);
    }

    /** Ödeme süresi doldu. Yalnızca bekleyen siparişi etkiler; sonradan ödeme bildirilirse yine işlenir. */
    @Transactional
    public void expire(String orderNo) {
        PaymentOrder order = locked(orderNo);
        if (order.getStatus() == Status.PENDING) {
            order.setStatus(Status.EXPIRED);
            event(order, PaymentEvent.Type.EXPIRED, null);
        }
    }

    @Transactional(readOnly = true)
    public List<PaymentResponses.Order> history(Long parentId) {
        return orders.findByParentIdOrderByCreatedAtDesc(parentId).stream().map(PaymentResponses.Order::of).toList();
    }

    /** Ebeveynin kendi siparişi; başkasının siparişi "bulunamadı" görünür. */
    @Transactional(readOnly = true)
    public PaymentResponses.Order find(Long parentId, String orderNo) {
        return orders.findByOrderNo(orderNo).filter(o -> o.getParent() != null && o.getParent().getId().equals(parentId))
                .map(PaymentResponses.Order::of).orElseThrow(() -> new NotFoundException("Sipariş bulunamadı"));
    }

    /** Oturumsuz sonuç sayfası için; kişisel bilgi içermez. */
    @Transactional(readOnly = true)
    public PaymentResponses.Order byNumber(String orderNo) {
        return orders.findByOrderNo(orderNo).map(PaymentResponses.Order::of)
                .orElseThrow(() -> new NotFoundException("Sipariş bulunamadı"));
    }

    @Transactional(readOnly = true)
    public Optional<String> numberByToken(String token) {
        return orders.findByProviderToken(token).map(PaymentOrder::getOrderNo);
    }

    /** Para iade edildi (iade ya da kart itirazı): siparişin kredileri geri alınır. Ödenmiş durumda değilse false döner. */
    @Transactional
    public boolean refund(String orderNo, String reason) {
        PaymentOrder order = locked(orderNo);
        if (order.getStatus() != Status.PAID) {
            return false;
        }
        order.setStatus(Status.REFUNDED);
        order.setRefundedAt(Instant.now());
        event(order, PaymentEvent.Type.REFUNDED, reason);
        if (order.getParent() != null) {
            billing.reversePurchasedCredits(order);
        }
        return true;
    }

    private PaymentOrder locked(String orderNo) {
        return orders.findForUpdate(orderNo).orElseThrow(() -> new NotFoundException("Sipariş bulunamadı"));
    }

    private Completion review(PaymentOrder order, PaymentEvent.Type type, String detail) {
        // Bekleyen sipariş düzenli yoklanır; aynı sorun her yoklamada yeniden yazılmaz
        if (!events.existsByOrderIdAndTypeAndDetail(order.getId(), type, detail)) {
            event(order, type, detail);
            log.warn("Ödeme incelenmeli: sipariş={} olay={}", order.getOrderNo(), type);
        }
        return Completion.NEEDS_REVIEW;
    }

    private void event(PaymentOrder order, PaymentEvent.Type type, String detail) {
        PaymentEvent event = new PaymentEvent();
        event.setOrder(order);
        event.setType(type);
        event.setDetail(detail == null || detail.length() <= 500 ? detail : detail.substring(0, 500));
        events.save(event);
    }

    private static String newOrderNo() {
        return "MD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
    }
}

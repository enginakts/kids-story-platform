package com.kidstory.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Siparişin olay günlüğü. Kart verisi ya da kişisel veri yazılmaz. */
@Getter @Setter
@Entity @Table(name = "payment_events")
public class PaymentEvent extends CreatedEntity {

    public enum Type {
        CREATED, PAID, FAILED, EXPIRED, REFUNDED,
        /** Sağlayıcının bildirdiği tutar ya da para birimi siparişle uyuşmuyor; kredi verilmedi. */
        AMOUNT_MISMATCH,
        /** Ödenmiş siparişe ikinci bir ödeme geldi; fazla ödeme elle iade edilmeli. */
        DUPLICATE_PAYMENT,
        /** Ödeme kimliği başka bir siparişte kullanılmış; kredi verilmedi. */
        PAYMENT_REUSED,
        /** Ödeme alındı ama hesap silinmiş; elle iade edilmeli. */
        ACCOUNT_MISSING
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private PaymentOrder order;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private Type type;

    @Column(length = 500)
    private String detail;
}

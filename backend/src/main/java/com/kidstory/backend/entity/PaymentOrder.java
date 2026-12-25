package com.kidstory.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Bir satın alma girişimi. Durumu yalnızca PaymentOrderService değiştirir. */
@Getter @Setter
@Entity @Table(name = "payment_orders")
public class PaymentOrder extends CreatedEntity {

    public enum Channel { IYZICO, GOOGLE_PLAY, APPLE }

    public enum Status { PENDING, PAID, FAILED, EXPIRED, REFUNDED }

    /** Ebeveyne ve destek ekibine gösterilen numara; sağlayıcıyla eşleştirmede de kullanılır. */
    @Column(name = "order_no", nullable = false, unique = true, updatable = false, length = 40)
    private String orderNo;

    /** Hesap silindiyse null. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Parent parent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "amount_kurus", nullable = false)
    private int amountKurus;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "provider_payment_id", length = 200)
    private String providerPaymentId;

    /** Ödeme sayfasının sağlayıcıdaki belirteci. */
    @Column(name = "provider_token", unique = true, length = 200)
    private String providerToken;

    @Column(name = "paid_at")
    private Instant paidAt;

    /** Alınan planın bitişi; ödenmemiş siparişte null. */
    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    private List<PaymentOrderItem> items = new ArrayList<>();

    public int storyCredits() {
        return items.stream().mapToInt(i -> i.getStoryCredits() * i.getQuantity()).sum();
    }
}

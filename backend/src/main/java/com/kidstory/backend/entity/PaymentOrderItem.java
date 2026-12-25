package com.kidstory.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Sipariş kalemi; ad, kredi ve fiyat sipariş anındaki değerlerdir; süre de öyle. */
@Getter @Setter
@Entity @Table(name = "payment_order_items")
public class PaymentOrderItem extends IdEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private PaymentOrder order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "package_id", nullable = false)
    private CreditPackage creditPackage;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "story_credits", nullable = false)
    private int storyCredits;

    @Column(name = "unit_price_kurus", nullable = false)
    private int unitPriceKurus;

    @Column(name = "validity_months", nullable = false)
    private int validityMonths = 12;

    @Column(nullable = false)
    private int quantity = 1;
}

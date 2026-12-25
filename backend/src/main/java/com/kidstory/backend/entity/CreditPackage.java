package com.kidstory.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Satılan kredi paketi. Fiyat kuruş cinsindendir (KDV dahil). */
@Getter @Setter
@Entity @Table(name = "credit_packages")
public class CreditPackage extends CreatedEntity {

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "story_credits", nullable = false)
    private int storyCredits;

    /** Bu paketi alan hesabın ekleyebileceği en çok çocuk profili. */
    @Column(name = "max_child_profiles", nullable = false)
    private int maxChildProfiles = 3;

    /** Satın alma gününden itibaren geçerlilik (ay): krediler, Keşfet ve çocuk sınırı bu süreyle sınırlıdır. */
    @Column(name = "validity_months", nullable = false)
    private int validityMonths = 12;

    /** Keşfet bu pakette reklamsızdır. */
    @Column(name = "ad_free", nullable = false)
    private boolean adFree;

    @Column(name = "price_kurus", nullable = false)
    private int priceKurus;

    /** Üstü çizili fiyat; indirimli olmayan pakette null. */
    @Column(name = "list_price_kurus")
    private Integer listPriceKurus;

    @Column(length = 40)
    private String badge;

    @Column(nullable = false, length = 3)
    private String currency = "TRY";

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "google_product_id", unique = true, length = 100)
    private String googleProductId;

    @Column(name = "apple_product_id", unique = true, length = 100)
    private String appleProductId;
}

package com.kidstory.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Getter @Setter
@Entity @Table(name = "credit_wallets")
public class CreditWallet extends IdEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_id", nullable = false, unique = true)
    private Parent parent;

    @Column(name = "story_credit_balance", nullable = false)
    private int storyCreditBalance = 3;

    /** Harcanmış krediyi karşılayan ödeme iade edildiyse kalan borç. Defter toplamı = bakiye - borç. */
    @Column(name = "story_credit_debt", nullable = false)
    private int storyCreditDebt;

    @Column(name = "interactive_credit_balance", nullable = false)
    private int interactiveCreditBalance = 1;

    /** Eşzamanlı isteklerde aynı kredinin iki kez harcanmasını engeller. */
    @Version
    @Column(nullable = false)
    private long version;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Yükleme önce borcu kapatır, kalanı bakiyeye eklenir. */
    public void addStoryCredits(int amount) {
        int settled = Math.min(storyCreditDebt, amount);
        storyCreditDebt -= settled;
        storyCreditBalance += amount - settled;
    }

    /** Geri alma bakiyeyi eksiye düşürmez; yetmeyen kısım borç olur. */
    public void takeBackStoryCredits(int amount) {
        int taken = Math.min(storyCreditBalance, amount);
        storyCreditBalance -= taken;
        storyCreditDebt += amount - taken;
    }
}

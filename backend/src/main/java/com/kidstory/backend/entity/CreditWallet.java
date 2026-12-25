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

    /** Bakiyenin plan bitince silinecek kısmı; kalanı (hediye, yönetici eklemesi) süresizdir. */
    @Column(name = "plan_credit_balance", nullable = false)
    private int planCreditBalance;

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

    /** Planla gelen kredi: borçtan kalan kısmı plan süresiyle sınırlıdır. */
    public void addPlanCredits(int amount) {
        int before = storyCreditBalance;
        addStoryCredits(amount);
        planCreditBalance += storyCreditBalance - before;
    }

    /** 1 kredi harcar; önce süreli krediler gider. Plan kredisi harcandıysa true döner. */
    public boolean spendStoryCredit() {
        int plan = planCredits();
        storyCreditBalance--;
        planCreditBalance = Math.max(0, plan - 1);
        return plan > 0;
    }

    /** Süresi biten plan kredilerini siler, silinen miktarı döner. */
    public int expirePlanCredits() {
        int expired = planCredits();
        storyCreditBalance -= expired;
        planCreditBalance = 0;
        return expired;
    }

    /** Bakiye başka bir yoldan azaldıysa plan kredisi bakiyeden fazla sayılmaz. */
    public int planCredits() {
        return Math.min(planCreditBalance, storyCreditBalance);
    }

    /** Ödemesi iade edilen kredi geri alınır. Bakiye eksiye düşmez; yetmeyen kısım borç olur. */
    public void takeBackStoryCredits(int amount) {
        int taken = Math.min(storyCreditBalance, amount);
        planCreditBalance = Math.max(0, planCredits() - taken);
        storyCreditBalance -= taken;
        storyCreditDebt += amount - taken;
    }
}

package com.kidstory.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/** Ebeveynin ödeme ve fatura için kaydettiği telefon ve adres. Her ebeveynin en çok bir kaydı olur. */
@Getter @Setter
@Entity @Table(name = "billing_contacts")
public class BillingContact {

    @Id
    @Column(name = "parent_id")
    private Long parentId;

    /** +905XXXXXXXXX biçiminde. */
    @Column(nullable = false, length = 13)
    private String phone;

    @Column(nullable = false, length = 50)
    private String city;

    @Column(nullable = false, length = 300)
    private String address;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

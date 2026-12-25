package com.kidstory.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Getter @Setter
@Entity @Table(name = "parents")
public class Parent extends CreatedEntity {

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /** false: hesap Google ile açıldı ya da eski parolası kapatıldı; ebeveyn henüz kendi parolasını belirlemedi. */
    @Column(name = "password_set", nullable = false)
    private boolean passwordSet = true;

    /** Bağlı Google hesabının değişmeyen kimliği. */
    @Column(name = "google_subject", unique = true)
    private String googleSubject;

    @Column(name = "google_confirmed_at")
    private Instant googleConfirmedAt;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "phone_number", length = 30)
    private String phoneNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Column(name = "preferred_language", nullable = false, length = 10)
    private String preferredLanguage = "tr";

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "is_email_verified", nullable = false)
    private boolean emailVerified;

    /** Artınca bütün açık oturumlar kapanır. Yalnızca RefreshTokenService.revokeAll değiştirir. */
    @Column(name = "session_version", insertable = false, updatable = false)
    private int sessionVersion;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

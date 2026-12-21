package vn.edu.drl.backend.model;

import jakarta.persistence.*;
import lombok.Data;
import vn.edu.drl.backend.enu.Role;
import java.time.Instant;

@Data
@Entity
@Table(name = "users")
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_code", unique = true, length = 50)
    private String userCode;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(name = "status")
    private Integer status = 1;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private Role role;

    @Column(name = "position_title", length = 100)
    private String positionTitle;

    @Column(name = "dob")
    private java.time.LocalDate dob;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "major_id")
    private Major major;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dept_id")
    private Department department;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id")
    private ClassEntity classEntity;

    @Column(name = "academic_cohort", length = 50)
    private String academicCohort;

    @Column(name = "is_signer")
    private Boolean isSigner = false;

    @Column(name = "signature_specimen_url", columnDefinition = "TEXT")
    private String signatureSpecimenUrl;

    @Column(name = "signature_hash", length = 64)
    private String signatureHash;

    @Column(name = "signature_registered_at")
    private Instant signatureRegisteredAt;

    @Column(name = "is_signature_locked")
    private Boolean isSignatureLocked = false;

    @Column(name = "is_active")
    private Boolean isActive = true;

    @Column(name = "is_first_login")
    private Boolean isFirstLogin = false;

    @Column(name = "must_change_password")
    private Boolean mustChangePassword = false;

    @Column(name = "password_changed_at")
    private Instant passwordChangedAt;

    @Column(name = "email_reminders_enabled")
    private Boolean emailRemindersEnabled = true;

    @Column(name = "email_class_updates_enabled")
    private Boolean emailClassUpdatesEnabled = true;

    @Column(name = "signature_unlocked_until")
    private Instant signatureUnlockedUntil;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;
}

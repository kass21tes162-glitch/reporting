package com.bahrdar_university.incident_reporting_system.business.entity;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Job;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId = UUID.randomUUID();

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    public static final String AUTH_PROVIDER_LOCAL = "LOCAL";
    public static final String AUTH_PROVIDER_GOOGLE = "GOOGLE";

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Column(name = "google_subject", unique = true, length = 255)
    private String googleSubject;

    @Column(name = "auth_provider", nullable = false, length = 20)
    private String authProvider = AUTH_PROVIDER_LOCAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Job job = Job.OTHER;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Column(length = 30)
    private String phone;

    @Column(name = "session_version")
    private Long sessionVersion = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "reporter", fetch = FetchType.LAZY)
    private List<Incident> reportedIncidents = new ArrayList<>();

    @OneToMany(mappedBy = "assignedOfficer", fetch = FetchType.LAZY)
    private List<Incident> assignedIncidents = new ArrayList<>();

    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    private List<ResponderDevice> devices = new ArrayList<>();

    @OneToMany(mappedBy = "officer", fetch = FetchType.LAZY)
    private List<ResponderShift> shifts = new ArrayList<>();

    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    private List<Notification> notifications = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (publicId == null) {
            publicId = UUID.randomUUID();
        }
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
    public boolean isActive() { return accountStatus == AccountStatus.ACTIVE; }

    public boolean hasLocalPassword() { return passwordHash != null && !passwordHash.isBlank(); }

    public boolean isGoogleLinked() { return googleSubject != null && !googleSubject.isBlank(); }

    public long effectiveSessionVersion() {
        return sessionVersion == null ? 0L : sessionVersion;
    }

    public void bumpSessionVersion() {
        this.sessionVersion = effectiveSessionVersion() + 1L;
    }
}


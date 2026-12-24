package com.bahrdar_university.incident_reporting_system.business.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "sla_notification_history",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_sla_notif_history_dedup",
                columnNames = {"incident_id", "escalation_level", "channel", "recipient"}
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SlaNotificationHistory {

    public static final String LEVEL_ESCALATION_DUE = "ESCALATION_DUE";
    public static final String LEVEL_RESOLUTION_BREACHED = "RESOLUTION_BREACHED";

    public static final String CHANNEL_IN_APP = "IN_APP";
    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final String CHANNEL_SMS = "SMS";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_SKIPPED = "SKIPPED";
    public static final String STATUS_LOGGED = "LOGGED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id", nullable = false)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sla_policy_id")
    private SlaPolicy slaPolicy;

    @Column(name = "escalation_level", nullable = false, length = 40)
    private String escalationLevel;

    @Column(name = "channel", nullable = false, length = 20)
    private String channel;

    @Column(name = "recipient", nullable = false, length = 200)
    private String recipient;

    @Column(name = "recipient_name", length = 150)
    private String recipientName;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "attempts", nullable = false)
    private int attempts = 1;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}

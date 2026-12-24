package com.bahrdar_university.incident_reporting_system.business.enums;

import java.util.List;

/**
 * Keys for persistent admin-controlled system settings stored in {@code system_settings}.
 */
public enum SystemSettingKey {
    SLA_MONITOR_ENABLED(
            "SLA_MONITOR_ENABLED",
            "SLA Automatic Monitoring",
            "Enables or disables automatic background SLA breach and escalation monitoring.",
            true),
    SLA_SMS_ENABLED(
            "SLA_SMS_ENABLED",
            "Automatic SMS Notifications",
            "Enables or disables automatic SMS notifications triggered by SLA monitoring.",
            true),
    SLA_EMAIL_ENABLED(
            "SLA_EMAIL_ENABLED",
            "Automatic Email Notifications",
            "Enables or disables automatic Email notifications triggered by SLA monitoring.",
            true);

    public static final List<String> NOTIFICATION_KEYS = List.of(
            SLA_MONITOR_ENABLED.key,
            SLA_SMS_ENABLED.key,
            SLA_EMAIL_ENABLED.key
    );

    private final String key;
    private final String label;
    private final String description;
    private final boolean defaultEnabled;

    SystemSettingKey(String key, String label, String description, boolean defaultEnabled) {
        this.key = key;
        this.label = label;
        this.description = description;
        this.defaultEnabled = defaultEnabled;
    }

    public String getKey() {
        return key;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }

    public boolean isDefaultEnabled() {
        return defaultEnabled;
    }
}

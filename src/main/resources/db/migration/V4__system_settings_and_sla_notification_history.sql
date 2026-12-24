-- Persistent system settings for Admin-controlled SLA & notification toggles
CREATE TABLE IF NOT EXISTS system_settings (
    setting_key VARCHAR(100) PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL,
    description VARCHAR(500),
    updated_by_user_id BIGINT REFERENCES users(user_id) ON DELETE SET NULL,
    updated_by_name VARCHAR(150),
    updated_at TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

INSERT INTO system_settings (setting_key, setting_value, description, updated_by_user_id, updated_by_name, updated_at, version)
VALUES
    ('SLA_MONITOR_ENABLED', 'true', 'Enables or disables automatic background SLA breach and escalation monitoring.', NULL, 'System Default', CURRENT_TIMESTAMP, 0),
    ('SLA_SMS_ENABLED', 'true', 'Enables or disables automatic SMS notifications triggered by SLA monitoring.', NULL, 'System Default', CURRENT_TIMESTAMP, 0),
    ('SLA_EMAIL_ENABLED', 'true', 'Enables or disables automatic Email notifications triggered by SLA monitoring.', NULL, 'System Default', CURRENT_TIMESTAMP, 0)
ON CONFLICT (setting_key) DO NOTHING;

-- Persistent SLA notification delivery history with database-level duplicate prevention
CREATE TABLE IF NOT EXISTS sla_notification_history (
    history_id BIGSERIAL PRIMARY KEY,
    incident_id BIGINT NOT NULL REFERENCES incidents(incident_id) ON DELETE CASCADE,
    sla_policy_id BIGINT REFERENCES sla_policies(policy_id) ON DELETE SET NULL,
    escalation_level VARCHAR(40) NOT NULL,
    channel VARCHAR(20) NOT NULL,
    recipient VARCHAR(200) NOT NULL,
    recipient_name VARCHAR(150),
    status VARCHAR(20) NOT NULL,
    detail VARCHAR(500),
    attempts INTEGER NOT NULL DEFAULT 1,
    sent_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_sla_notif_history_dedup UNIQUE (incident_id, escalation_level, channel, recipient)
);

CREATE INDEX IF NOT EXISTS idx_sla_notif_history_incident_level
    ON sla_notification_history (incident_id, escalation_level);
CREATE INDEX IF NOT EXISTS idx_sla_notif_history_status_created
    ON sla_notification_history (status, created_at DESC);

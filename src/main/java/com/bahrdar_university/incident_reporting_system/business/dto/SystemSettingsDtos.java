package com.bahrdar_university.incident_reporting_system.business.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public final class SystemSettingsDtos {

    private SystemSettingsDtos() {
    }

    public record NotificationSettingsSnapshot(
            boolean slaMonitorEnabled,
            boolean slaSmsEnabled,
            boolean slaEmailEnabled) {
    }

    public record SystemSettingItemDto(
            String key,
            boolean enabled,
            String label,
            String description,
            LocalDateTime updatedAt,
            String updatedByName,
            String updatedByEmail) {
    }

    public record NotificationSettingsResponse(
            boolean slaMonitorEnabled,
            boolean slaSmsEnabled,
            boolean slaEmailEnabled,
            LocalDateTime lastUpdatedAt,
            String lastUpdatedByName,
            String lastUpdatedByEmail,
            List<SystemSettingItemDto> settings) {
    }

    public record UpdateNotificationSettingsRequest(
            @NotNull(message = "SLA automatic monitoring setting is required.") Boolean slaMonitorEnabled,
            @NotNull(message = "Automatic SMS notifications setting is required.") Boolean slaSmsEnabled,
            @NotNull(message = "Automatic Email notifications setting is required.") Boolean slaEmailEnabled) {
    }
}

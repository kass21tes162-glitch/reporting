package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.NotificationSettingsResponse;
import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.NotificationSettingsSnapshot;
import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.SystemSettingItemDto;
import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.UpdateNotificationSettingsRequest;
import com.bahrdar_university.incident_reporting_system.business.entity.SystemSetting;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.SystemSettingKey;
import com.bahrdar_university.incident_reporting_system.business.repository.SystemSettingRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import com.bahrdar_university.incident_reporting_system.security.AccessPolicy;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SystemSettingsService implements ISystemSettingsService {

    private static final String SYSTEM_DEFAULT_ACTOR = "System Default";

    private final SystemSettingRepository settings;
    private final CurrentUser currentUser;
    private final IAuditLogService auditLog;

    @Autowired
    public SystemSettingsService(SystemSettingRepository settings,
                                 CurrentUser currentUser,
                                 @Autowired(required = false) IAuditLogService auditLog) {
        this.settings = settings;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationSettingsResponse getNotificationSettings() {
        Map<String, SystemSetting> existing = loadSettingsMap();
        return toResponse(existing);
    }

    @Override
    @Transactional
    public NotificationSettingsResponse updateNotificationSettings(UserPrincipal principal,
                                                                   UpdateNotificationSettingsRequest request) {
        User admin = currentUser.load(principal);
        AccessPolicy.requireAdmin(admin, "Only administrators can update system notification settings.");

        LocalDateTime now = LocalDateTime.now();
        Map<String, SystemSetting> existing = loadSettingsMap();
        List<String> changes = new ArrayList<>();

        updateSettingIfChanged(existing, SystemSettingKey.SLA_MONITOR_ENABLED,
                request.slaMonitorEnabled(), admin, now, changes);
        updateSettingIfChanged(existing, SystemSettingKey.SLA_SMS_ENABLED,
                request.slaSmsEnabled(), admin, now, changes);
        updateSettingIfChanged(existing, SystemSettingKey.SLA_EMAIL_ENABLED,
                request.slaEmailEnabled(), admin, now, changes);

        if (!changes.isEmpty() && auditLog != null) {
            auditLog.record(admin,
                    "SYSTEM_SETTINGS_UPDATED",
                    "SYSTEM_SETTINGS",
                    "NOTIFICATIONS",
                    "Updated SLA notification settings: " + String.join(", ", changes));
        }

        return toResponse(existing);
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationSettingsSnapshot getNotificationSettingsSnapshot() {
        Map<String, SystemSetting> existing = loadSettingsMap();
        return new NotificationSettingsSnapshot(
                readBoolean(existing, SystemSettingKey.SLA_MONITOR_ENABLED),
                readBoolean(existing, SystemSettingKey.SLA_SMS_ENABLED),
                readBoolean(existing, SystemSettingKey.SLA_EMAIL_ENABLED));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSlaMonitorEnabled() {
        return getNotificationSettingsSnapshot().slaMonitorEnabled();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSlaSmsEnabled() {
        return getNotificationSettingsSnapshot().slaSmsEnabled();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSlaEmailEnabled() {
        return getNotificationSettingsSnapshot().slaEmailEnabled();
    }

    private Map<String, SystemSetting> loadSettingsMap() {
        Map<String, SystemSetting> map = new LinkedHashMap<>();
        for (SystemSetting s : settings.findAllWithUpdaterByKeyIn(SystemSettingKey.NOTIFICATION_KEYS)) {
            map.put(s.getSettingKey(), s);
        }
        return map;
    }

    private void updateSettingIfChanged(Map<String, SystemSetting> map,
                                        SystemSettingKey keyDef,
                                        boolean desiredValue,
                                        User admin,
                                        LocalDateTime now,
                                        List<String> changes) {
        SystemSetting setting = map.get(keyDef.getKey());
        if (setting == null) {
            setting = new SystemSetting();
            setting.setSettingKey(keyDef.getKey());
            setting.setSettingValue(Boolean.toString(desiredValue));
            setting.setDescription(keyDef.getDescription());
            setting.setUpdatedBy(admin);
            setting.setUpdatedByName(admin.getFullName());
            setting.setUpdatedAt(now);
            SystemSetting saved = settings.saveAndFlush(setting);
            map.put(keyDef.getKey(), saved);
            changes.add(keyDef.getKey() + "=" + desiredValue);
            return;
        }

        boolean currentValue = setting.asBoolean(keyDef.isDefaultEnabled());
        if (currentValue != desiredValue) {
            setting.setSettingValue(Boolean.toString(desiredValue));
            setting.setDescription(keyDef.getDescription());
            setting.setUpdatedBy(admin);
            setting.setUpdatedByName(admin.getFullName());
            setting.setUpdatedAt(now);
            SystemSetting saved = settings.saveAndFlush(setting);
            map.put(keyDef.getKey(), saved);
            changes.add(keyDef.getKey() + ": " + currentValue + " -> " + desiredValue);
        }
    }

    private static boolean readBoolean(Map<String, SystemSetting> map, SystemSettingKey keyDef) {
        SystemSetting s = map.get(keyDef.getKey());
        return s != null ? s.asBoolean(keyDef.isDefaultEnabled()) : keyDef.isDefaultEnabled();
    }

    private static NotificationSettingsResponse toResponse(Map<String, SystemSetting> map) {
        List<SystemSettingItemDto> items = List.of(
                toItemDto(map.get(SystemSettingKey.SLA_MONITOR_ENABLED.getKey()), SystemSettingKey.SLA_MONITOR_ENABLED),
                toItemDto(map.get(SystemSettingKey.SLA_SMS_ENABLED.getKey()), SystemSettingKey.SLA_SMS_ENABLED),
                toItemDto(map.get(SystemSettingKey.SLA_EMAIL_ENABLED.getKey()), SystemSettingKey.SLA_EMAIL_ENABLED)
        );

        SystemSettingItemDto latest = items.stream()
                .filter(i -> i.updatedAt() != null)
                .max(Comparator.comparing(SystemSettingItemDto::updatedAt))
                .orElse(null);

        return new NotificationSettingsResponse(
                items.get(0).enabled(),
                items.get(1).enabled(),
                items.get(2).enabled(),
                latest != null ? latest.updatedAt() : null,
                latest != null ? latest.updatedByName() : SYSTEM_DEFAULT_ACTOR,
                latest != null ? latest.updatedByEmail() : null,
                items);
    }

    private static SystemSettingItemDto toItemDto(SystemSetting setting, SystemSettingKey keyDef) {
        if (setting == null) {
            return new SystemSettingItemDto(
                    keyDef.getKey(),
                    keyDef.isDefaultEnabled(),
                    keyDef.getLabel(),
                    keyDef.getDescription(),
                    null,
                    SYSTEM_DEFAULT_ACTOR,
                    null);
        }
        User updater = setting.getUpdatedBy();
        String updaterName = updater != null
                ? updater.getFullName()
                : (setting.getUpdatedByName() != null && !setting.getUpdatedByName().isBlank()
                ? setting.getUpdatedByName()
                : SYSTEM_DEFAULT_ACTOR);
        String updaterEmail = updater != null ? updater.getEmail() : null;
        return new SystemSettingItemDto(
                keyDef.getKey(),
                setting.asBoolean(keyDef.isDefaultEnabled()),
                keyDef.getLabel(),
                setting.getDescription() != null && !setting.getDescription().isBlank()
                        ? setting.getDescription()
                        : keyDef.getDescription(),
                setting.getUpdatedAt(),
                updaterName,
                updaterEmail);
    }
}

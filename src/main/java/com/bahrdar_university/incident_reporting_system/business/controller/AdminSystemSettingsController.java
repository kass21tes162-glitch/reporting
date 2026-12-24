package com.bahrdar_university.incident_reporting_system.business.controller;

import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.NotificationSettingsResponse;
import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.UpdateNotificationSettingsRequest;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AllArgsConstructor
@RestController
@RequestMapping("/api/admin/system-settings/notifications")
public class AdminSystemSettingsController {

    private final ISystemSettingsService systemSettingsService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public NotificationSettingsResponse getNotificationSettings() {
        return systemSettingsService.getNotificationSettings();
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public NotificationSettingsResponse updateNotificationSettings(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateNotificationSettingsRequest request) {
        return systemSettingsService.updateNotificationSettings(principal, request);
    }
}

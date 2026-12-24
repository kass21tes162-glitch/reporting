package com.bahrdar_university.incident_reporting_system.business.service.interfaces;

import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.NotificationSettingsResponse;
import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.NotificationSettingsSnapshot;
import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.UpdateNotificationSettingsRequest;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;

public interface ISystemSettingsService {

    NotificationSettingsResponse getNotificationSettings();

    NotificationSettingsResponse updateNotificationSettings(UserPrincipal principal,
                                                            UpdateNotificationSettingsRequest request);

    NotificationSettingsSnapshot getNotificationSettingsSnapshot();

    boolean isSlaMonitorEnabled();

    boolean isSlaSmsEnabled();

    boolean isSlaEmailEnabled();
}

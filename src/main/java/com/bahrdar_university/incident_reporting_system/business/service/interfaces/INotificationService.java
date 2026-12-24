package com.bahrdar_university.incident_reporting_system.business.service.interfaces;

import com.bahrdar_university.incident_reporting_system.business.dto.NotificationDtos.NotificationDto;
import com.bahrdar_university.incident_reporting_system.business.dto.NotificationDtos.UnreadCount;
import com.bahrdar_university.incident_reporting_system.business.dto.PageResponse;
import com.bahrdar_university.incident_reporting_system.business.entity.Incident;
import com.bahrdar_university.incident_reporting_system.business.entity.User;

import java.util.Map;
import java.util.UUID;

public interface INotificationService {
    void notifyUser(User user, Incident incident, String message);

    default void saveInAppOnly(User user, Incident incident, String message) {
    }

    void notifyAdmins(Incident incident, Long excludeUserId, String message);

    default void notifyUrgentIncidentSms(Incident incident, Long excludeUserId, boolean includeReporter, String smsMessage) {
    }

    default Map<String, String> resolveUrgentSmsTargets(Incident incident, Long excludeUserId, boolean includeReporter) {
        return Map.of();
    }

    default void notifyUserSms(User user, Incident incident, String smsMessage) {
    }

    PageResponse<NotificationDto> list(Long userId, boolean unreadOnly, int page, int size);

    UnreadCount unreadCount(Long userId);

    NotificationDto markRead(Long userId, UUID notificationId);

    int markAllRead(Long userId);

    void delete(Long userId, UUID notificationId);

    int deleteAll(Long userId);
}

package com.bahrdar_university.incident_reporting_system.business.service.interfaces;

public interface IEmailNotificationService {

    boolean isConfigured();

    void sendIncidentAlert(String toEmail, String recipientName, String reference, String message);

    boolean sendPasswordResetEmail(String toEmail, String recipientName, String resetCode,
                                   int expiryMinutes, boolean triggeredByAdmin);

    default void sendPasswordChangedEmail(String toEmail, String recipientName) {
    }
}

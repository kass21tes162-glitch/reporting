package com.bahrdar_university.incident_reporting_system.business.service.interfaces;

public interface IEmailNotificationService {

    record EmailDeliveryResult(boolean sent, String status, String provider, String recipient, String message) {
    }

    boolean isConfigured();

    void sendIncidentAlert(String toEmail, String recipientName, String reference, String message);

    default EmailDeliveryResult sendIncidentAlertSync(String toEmail, String recipientName,
                                                      String reference, String message) {
        sendIncidentAlert(toEmail, recipientName, reference, message);
        return new EmailDeliveryResult(false, "UNKNOWN", "unknown", toEmail, "Sync check unsupported");
    }

    boolean sendPasswordResetEmail(String toEmail, String recipientName, String resetCode,
                                   int expiryMinutes, boolean triggeredByAdmin);

    default void sendPasswordChangedEmail(String toEmail, String recipientName) {
    }
}

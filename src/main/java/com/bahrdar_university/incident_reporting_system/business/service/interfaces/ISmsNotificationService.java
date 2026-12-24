package com.bahrdar_university.incident_reporting_system.business.service.interfaces;

public interface ISmsNotificationService {

    record SmsDeliveryResult(boolean sent, String status, String provider, String recipient, String message) {
    }

    boolean isConfigured();

    String providerName();

    void sendUrgentIncidentSms(String toPhone, String recipientName, String reference, String message);

    default SmsDeliveryResult sendSmsSync(String toPhone, String recipientName, String reference, String message) {
        sendUrgentIncidentSms(toPhone, recipientName, reference, message);
        return new SmsDeliveryResult(false, "UNKNOWN", providerName(), toPhone, "Sync check unsupported");
    }
}

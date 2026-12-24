package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class SmsNotificationServiceTest {

    private static final SmsNotificationService.HttpSender FAIL_IF_CALLED = (uri, ct, ah, av, body) -> {
        throw new AssertionError("HTTP sender should not be called");
    };

    @Test
    void normalizesEthiopianAndInternationalPhoneNumbers() {
        SmsNotificationService service = new SmsNotificationService(
                true, "log", "BiT-UCSIRS", "+251", "", "", "", "", "", "",
                FAIL_IF_CALLED, new ObjectMapper(), new NotificationDeliveryTracker());

        assertThat(service.normalizePhone("0911-22-33-44")).isEqualTo("+251911223344");
        assertThat(service.normalizePhone("+251 911 223344")).isEqualTo("+251911223344");
        assertThat(service.normalizePhone("00251911223344")).isEqualTo("+251911223344");
        assertThat(service.normalizePhone("abc")).isNull();
        assertThat(service.normalizePhone("123")).isNull();
    }

    @Test
    void logsUrgentSmsAndRecordsTrackerWhenProviderIsLog() {
        NotificationDeliveryTracker tracker = new NotificationDeliveryTracker();
        SmsNotificationService service = new SmsNotificationService(
                true, "log", "BiT-UCSIRS", "+251", "", "", "", "", "", "",
                FAIL_IF_CALLED, new ObjectMapper(), tracker);

        assertThat(service.isConfigured()).isTrue();
        service.sendUrgentIncidentSms("0911223344", "Campus Admin", "INC-000010", "Fire alarm at Library");

        assertThat(tracker.recent(5)).hasSize(1);
        var entry = tracker.recent(5).getFirst();
        assertThat(entry.channel()).isEqualTo("SMS");
        assertThat(entry.recipient()).isEqualTo("+251911223344");
        assertThat(entry.reference()).isEqualTo("INC-000010");
        assertThat(entry.status()).isEqualTo("LOGGED");
        assertThat(entry.detail()).contains("[BiT UCSIRS URGENT").contains("Fire alarm at Library");
    }

    @Test
    void sendsWebhookSmsWithBearerToken() {
        AtomicReference<URI> capturedUri = new AtomicReference<>();
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();

        SmsNotificationService.HttpSender sender = (uri, ct, ah, av, body) -> {
            calls.incrementAndGet();
            capturedUri.set(uri);
            capturedAuth.set(av);
            capturedBody.set(body);
            return new SmsNotificationService.HttpResult(200, "{\"ok\":true}");
        };

        NotificationDeliveryTracker tracker = new NotificationDeliveryTracker();
        SmsNotificationService service = new SmsNotificationService(
                true, "webhook", "BiT-UCSIRS", "+251", "", "", "",
                "https://sms.example.et/send", "secret-token", "Authorization",
                sender, new ObjectMapper(), tracker);

        assertThat(service.isConfigured()).isTrue();
        service.sendUrgentIncidentSms("0912345678", "Security Officer", "INC-000099", "Medical emergency");

        assertThat(calls.get()).isEqualTo(1);
        assertThat(capturedUri.get().toString()).isEqualTo("https://sms.example.et/send");
        assertThat(capturedAuth.get()).isEqualTo("Bearer secret-token");
        assertThat(capturedBody.get()).contains("+251912345678").contains("Medical emergency");
        assertThat(tracker.recent(5).getFirst().status()).isEqualTo("SENT");
    }

    @Test
    void sendsTwilioSmsWithBasicAuth() {
        AtomicReference<URI> capturedUri = new AtomicReference<>();
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        SmsNotificationService.HttpSender sender = (uri, ct, ah, av, body) -> {
            capturedUri.set(uri);
            capturedAuth.set(av);
            capturedBody.set(body);
            return new SmsNotificationService.HttpResult(201, "{\"sid\":\"SM123\"}");
        };

        NotificationDeliveryTracker tracker = new NotificationDeliveryTracker();
        SmsNotificationService service = new SmsNotificationService(
                true, "twilio", "BiT-UCSIRS", "+251", "AC123", "tok123", "+15550001111",
                "", "", "", sender, new ObjectMapper(), tracker);

        assertThat(service.isConfigured()).isTrue();
        service.sendUrgentIncidentSms("0912345678", "Admin", "INC-000077", "Power outage");

        assertThat(capturedUri.get().toString())
                .isEqualTo("https://api.twilio.com/2010-04-01/Accounts/AC123/Messages.json");
        assertThat(capturedAuth.get()).startsWith("Basic ");
        assertThat(capturedBody.get()).contains("To=%2B251912345678").contains("From=%2B15550001111");
        assertThat(tracker.recent(5).getFirst().status()).isEqualTo("SENT");
    }

    @Test
    void skipsWhenSmsIsDisabled() {
        NotificationDeliveryTracker tracker = new NotificationDeliveryTracker();
        SmsNotificationService service = new SmsNotificationService(
                false, "log", "BiT-UCSIRS", "+251", "", "", "", "", "", "",
                FAIL_IF_CALLED, new ObjectMapper(), tracker);

        assertThat(service.isConfigured()).isFalse();
        service.sendUrgentIncidentSms("0911223344", "Admin", "INC-000001", "Urgent alert");

        assertThat(tracker.recent(5).getFirst().status()).isEqualTo("SKIPPED");
    }

    @Test
    void sendsAfroMessageSmsAndDetectsAcknowledgeError() {
        AtomicReference<URI> capturedUri = new AtomicReference<>();
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        SmsNotificationService.HttpSender sender = (uri, ct, ah, av, body) -> {
            capturedUri.set(uri);
            capturedAuth.set(av);
            capturedBody.set(body);
            return new SmsNotificationService.HttpResult(200, "{\"acknowledge\":\"success\"}");
        };

        NotificationDeliveryTracker tracker = new NotificationDeliveryTracker();
        SmsNotificationService service = new SmsNotificationService(
                true, "afromessage", "BiT-UCSIRS", "+251", "", "", "",
                "", "afro-token-123", "Authorization",
                sender, new ObjectMapper(), tracker);

        assertThat(service.isConfigured()).isTrue();
        service.sendUrgentIncidentSms("0992741269", "Kassa Admin", "INC-000030", "Urgent fire report");

        assertThat(capturedUri.get().toString()).isEqualTo("https://api.afromessage.com/api/send");
        assertThat(capturedAuth.get()).isEqualTo("Bearer afro-token-123");
        assertThat(capturedBody.get()).contains("+251992741269").doesNotContain("\"from\":\"BiT-UCSIRS\"");
        assertThat(tracker.recent(5).getFirst().status()).isEqualTo("SENT");

        SmsNotificationService.HttpSender errSender = (uri, ct, ah, av, body) ->
                new SmsNotificationService.HttpResult(200, "{\"acknowledge\":\"error\",\"response\":{\"errors\":[\"Invalid token\"]}}");
        SmsNotificationService failing = new SmsNotificationService(
                true, "afromessage", "BiT-UCSIRS", "+251", "", "", "",
                "", "bad-token", "Authorization",
                errSender, new ObjectMapper(), tracker);
        var failRes = failing.sendSmsSync("0992741269", "Kassa Admin", "INC-000031", "Test");
        assertThat(failRes.sent()).isFalse();
        assertThat(failRes.status()).isEqualTo("FAILED");
        assertThat(tracker.recent(5).getFirst().status()).isEqualTo("FAILED");
    }

    @Test
    void avoidsDoubleCountryCodeAndNeverReportsFalseSuccess() {
        SmsNotificationService.HttpSender okSender = (uri, ct, ah, av, body) ->
                new SmsNotificationService.HttpResult(200, "{\"acknowledge\":\"success\"}");
        NotificationDeliveryTracker tracker = new NotificationDeliveryTracker();
        SmsNotificationService afro = new SmsNotificationService(
                true, "afromessage", "e80ad9d8-adf3-463f-80f4-7c4b39f7f164", "+251", "", "", "",
                "", "token-123", "Authorization",
                okSender, new ObjectMapper(), tracker);

        assertThat(afro.normalizePhone("251992741269")).isEqualTo("+251992741269");
        var okRes = afro.sendSmsSync("251992741269", "Admin", "INC-000032", "Urgent test");
        assertThat(okRes.sent()).isTrue();
        assertThat(okRes.status()).isEqualTo("SENT");

        SmsNotificationService logOnly = new SmsNotificationService(
                true, "log", "BiT-UCSIRS", "+251", "", "", "", "", "", "",
                FAIL_IF_CALLED, new ObjectMapper(), tracker);
        var logRes = logOnly.sendSmsSync("0911223344", "Admin", "INC-000033", "Test");
        assertThat(logRes.sent()).isFalse();
        assertThat(logRes.status()).isEqualTo("LOGGED");
    }
}

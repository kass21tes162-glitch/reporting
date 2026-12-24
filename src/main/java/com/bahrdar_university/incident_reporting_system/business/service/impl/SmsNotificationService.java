package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISmsNotificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Best-effort async SMS notification sender for urgent BiT UCSIRS incidents.
 * Supports three providers configured via {@code ucsirs.sms.provider}:
 * <ul>
 *   <li>{@code log} (default): logs SMS dispatches locally for development/testing</li>
 *   <li>{@code afromessage}: sends real Ethiopian SMS via AfroMessage API</li>
 *   <li>{@code twilio}: sends real SMS via Twilio REST API</li>
 *   <li>{@code webhook}: posts JSON payload to a custom HTTP SMS gateway</li>
 * </ul>
 */
@Service
public class SmsNotificationService implements ISmsNotificationService {

    private static final Logger log = LoggerFactory.getLogger(SmsNotificationService.class);
    private static final int MAX_SMS_LENGTH = 320;

    @FunctionalInterface
    interface HttpSender {
        HttpResult post(URI uri, String contentType, String authHeaderName, String authHeaderValue, String body)
                throws Exception;
    }

    record HttpResult(int statusCode, String body) {
    }

    private final boolean enabled;
    private final String provider;
    private final String senderId;
    private final String defaultCountryCode;
    private final String twilioAccountSid;
    private final String twilioAuthToken;
    private final String twilioFromNumber;
    private final String webhookUrl;
    private final String webhookApiKey;
    private final String webhookAuthHeader;
    private final HttpSender httpSender;
    private final ObjectMapper objectMapper;
    private final NotificationDeliveryTracker tracker;

    public SmsNotificationService(
            boolean enabled,
            String provider,
            String senderId,
            String defaultCountryCode,
            String twilioAccountSid,
            String twilioAuthToken,
            String twilioFromNumber,
            String webhookUrl,
            String webhookApiKey,
            String webhookAuthHeader,
            HttpSender httpSender,
            ObjectMapper objectMapper,
            NotificationDeliveryTracker tracker) {
        this.enabled = enabled;
        this.provider = provider == null ? "log" : provider.trim().toLowerCase(Locale.ROOT);
        this.senderId = senderId == null || senderId.isBlank() ? "BiT-UCSIRS" : senderId.trim();
        this.defaultCountryCode = defaultCountryCode == null ? "+251" : defaultCountryCode.trim();
        this.twilioAccountSid = twilioAccountSid == null ? "" : twilioAccountSid.trim();
        this.twilioAuthToken = twilioAuthToken == null ? "" : twilioAuthToken.trim();
        this.twilioFromNumber = twilioFromNumber == null ? "" : twilioFromNumber.trim();
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
        this.webhookApiKey = webhookApiKey == null ? "" : webhookApiKey.trim();
        this.webhookAuthHeader = webhookAuthHeader == null || webhookAuthHeader.isBlank()
                ? "Authorization" : webhookAuthHeader.trim();
        this.httpSender = httpSender != null ? httpSender : defaultHttpSender();
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.tracker = tracker;
    }

    private static HttpSender defaultHttpSender() {
        HttpClient client = HttpClientSupport.newHttpClient(Duration.ofSeconds(8));
        return (uri, contentType, authName, authVal, body) -> {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", contentType)
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (authVal != null && !authVal.isBlank() && authName != null && !authName.isBlank()) {
                builder.header(authName, authVal);
            }
            HttpResponse<String> resp = HttpClientSupport.sendWithConnectRetry(
                    client, builder.build(), HttpResponse.BodyHandlers.ofString());
            return new HttpResult(resp.statusCode(), resp.body());
        };
    }

    @Autowired
    public SmsNotificationService(
            @Value("${ucsirs.sms.enabled:false}") boolean enabled,
            @Value("${ucsirs.sms.provider:log}") String provider,
            @Value("${ucsirs.sms.from:BiT-UCSIRS}") String senderId,
            @Value("${ucsirs.sms.default-country-code:+251}") String defaultCountryCode,
            @Value("${ucsirs.sms.twilio.account-sid:}") String twilioAccountSid,
            @Value("${ucsirs.sms.twilio.auth-token:}") String twilioAuthToken,
            @Value("${ucsirs.sms.twilio.from-number:}") String twilioFromNumber,
            @Value("${ucsirs.sms.webhook.url:}") String webhookUrl,
            @Value("${ucsirs.sms.webhook.api-key:}") String webhookApiKey,
            @Value("${ucsirs.sms.webhook.auth-header:Authorization}") String webhookAuthHeader,
            ObjectMapper objectMapper,
            @Autowired(required = false) NotificationDeliveryTracker tracker) {
        this(enabled, provider, senderId, defaultCountryCode, twilioAccountSid, twilioAuthToken,
                twilioFromNumber, webhookUrl, webhookApiKey, webhookAuthHeader, null, objectMapper, tracker);
    }

    @Override
    public boolean isConfigured() {
        if (!enabled) {
            return false;
        }
        return switch (provider) {
            case "twilio" -> !twilioAccountSid.isBlank() && !twilioAuthToken.isBlank() && !twilioFromNumber.isBlank();
            case "afromessage" -> !webhookApiKey.isBlank();
            case "webhook" -> !webhookUrl.isBlank();
            case "log" -> true;
            default -> false;
        };
    }

    @Override
    public String providerName() {
        return provider;
    }

    @Override
    @Async
    public void sendUrgentIncidentSms(String toPhone, String recipientName, String reference, String message) {
        sendSmsSync(toPhone, recipientName, reference, message);
    }

    @Override
    public SmsDeliveryResult sendSmsSync(String toPhone, String recipientName, String reference, String message) {
        if (message == null || message.isBlank()) {
            return new SmsDeliveryResult(false, "SKIPPED", provider, toPhone, "SMS message is empty.");
        }
        String normalized = normalizePhone(toPhone);
        if (normalized == null) {
            if (toPhone != null && !toPhone.isBlank()) {
                log.warn("SMS alert skipped for invalid phone number '{}' ({})", toPhone, reference);
                record("SMS", toPhone.trim(), recipientName, reference, "FAILED", "Invalid phone number format");
            }
            return new SmsDeliveryResult(false, "FAILED", provider, toPhone, "Invalid phone number format.");
        }
        if (!isConfigured()) {
            log.warn("SMS alert NOT sent to {} ({}): SMS provider '{}' is disabled or incomplete.",
                    normalized, reference, provider);
            record("SMS", normalized, recipientName, reference, "SKIPPED", "SMS disabled or unconfigured");
            return new SmsDeliveryResult(false, "SKIPPED", provider, normalized,
                    "SMS provider '" + provider + "' is disabled or missing credentials.");
        }
        String body = formatSmsBody(reference, message);
        try {
            String detail = switch (provider) {
                case "twilio" -> sendViaTwilio(normalized, recipientName, reference, body);
                case "afromessage" -> sendViaAfroMessage(normalized, recipientName, reference, body);
                case "webhook" -> sendViaWebhook(normalized, recipientName, reference, body);
                case "log" -> {
                    log.info("[SMS-DISPATCH] To={} ({}) Ref={} Message=\"{}\"",
                            normalized, recipientName != null ? recipientName : "Recipient", reference, body);
                    record("SMS", normalized, recipientName, reference, "LOGGED", body);
                    yield "Logged locally (provider=log, no external SMS sent)";
                }
                default -> throw new IllegalStateException("Unsupported SMS provider: " + provider);
            };
            boolean actuallySent = !"log".equals(provider);
            return new SmsDeliveryResult(actuallySent, actuallySent ? "SENT" : "LOGGED", provider, normalized, detail);
        } catch (Exception ex) {
            String safeErr = sanitizeError(ex.getMessage(), ex.getClass().getSimpleName());
            log.error("Failed to send SMS via '{}' to {} for {}: {}", provider, normalized, reference, safeErr, ex);
            record("SMS", normalized, recipientName, reference, "FAILED", safeErr);
            return new SmsDeliveryResult(false, "FAILED", provider, normalized, safeErr);
        }
    }

    private String sendViaTwilio(String to, String recipientName, String reference, String body) throws Exception {
        String url = "https://api.twilio.com/2010-04-01/Accounts/"
                + URLEncoder.encode(twilioAccountSid, StandardCharsets.UTF_8) + "/Messages.json";
        String form = "To=" + URLEncoder.encode(to, StandardCharsets.UTF_8)
                + "&From=" + URLEncoder.encode(twilioFromNumber, StandardCharsets.UTF_8)
                + "&Body=" + URLEncoder.encode(body, StandardCharsets.UTF_8);
        String basicAuth = Base64.getEncoder().encodeToString(
                (twilioAccountSid + ":" + twilioAuthToken).getBytes(StandardCharsets.UTF_8));

        HttpResult resp = httpSender.post(URI.create(url), "application/x-www-form-urlencoded",
                "Authorization", "Basic " + basicAuth, form);
        if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
            log.info("Sent Twilio urgent SMS to {} for {}", to, reference);
            String detail = "Twilio HTTP " + resp.statusCode();
            record("SMS", to, recipientName, reference, "SENT", detail);
            return detail;
        }
        throw new IllegalStateException("Twilio returned HTTP " + resp.statusCode() + ": " + resp.body());
    }

    private String sendViaWebhook(String to, String recipientName, String reference, String body) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("to", to);
        payload.put("from", senderId);
        payload.put("recipientName", recipientName != null ? recipientName : "");
        payload.put("reference", reference != null ? reference : "");
        payload.put("message", body);

        String authValue = null;
        if (!webhookApiKey.isBlank()) {
            authValue = "Authorization".equalsIgnoreCase(webhookAuthHeader)
                    && !webhookApiKey.regionMatches(true, 0, "Bearer ", 0, 7)
                    ? "Bearer " + webhookApiKey
                    : webhookApiKey;
        }
        HttpResult resp = httpSender.post(URI.create(webhookUrl), "application/json",
                webhookAuthHeader, authValue, objectMapper.writeValueAsString(payload));
        if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
            log.info("Sent webhook urgent SMS to {} for {}", to, reference);
            String detail = "Webhook HTTP " + resp.statusCode();
            record("SMS", to, recipientName, reference, "SENT", detail);
            return detail;
        }
        throw new IllegalStateException("SMS webhook returned HTTP " + resp.statusCode());
    }

    private String sendViaAfroMessage(String to, String recipientName, String reference, String body) throws Exception {
        String endpoint = webhookUrl.isBlank() ? "https://api.afromessage.com/api/send" : webhookUrl;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("to", to);
        payload.put("message", body);
        if (!senderId.isBlank() && !"BiT-UCSIRS".equalsIgnoreCase(senderId)) {
            payload.put("from", senderId);
        }

        String token = webhookApiKey.regionMatches(true, 0, "Bearer ", 0, 7)
                ? webhookApiKey
                : "Bearer " + webhookApiKey;
        HttpResult resp = httpSender.post(URI.create(endpoint), "application/json",
                "Authorization", token, objectMapper.writeValueAsString(payload));
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("AfroMessage returned HTTP " + resp.statusCode() + ": " + resp.body());
        }
        String respBody = resp.body() == null ? "" : resp.body().trim();
        if (respBody.isBlank()) {
            throw new IllegalStateException("AfroMessage returned an empty response.");
        }
        if (respBody.startsWith("<")) {
            throw new IllegalStateException("AfroMessage returned HTML instead of JSON.");
        }
        var json = objectMapper.readTree(respBody);
        String ack = json.path("acknowledge").asText("");
        if (!"success".equalsIgnoreCase(ack)) {
            String errDetail = json.path("response").isMissingNode() ? respBody : json.path("response").toString();
            throw new IllegalStateException("AfroMessage error: " + errDetail);
        }
        log.info("Sent AfroMessage urgent SMS to {} for {}", to, reference);
        String detail = "AfroMessage HTTP " + resp.statusCode() + " (ack=success)";
        record("SMS", to, recipientName, reference, "SENT", detail);
        return detail;
    }

    /** Normalizes local/international phone strings into E.164-like format using defaultCountryCode when needed. */
    public String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String cleaned = raw.trim().replaceAll("[\\s()\\-]+", "");
        String ccDigits = defaultCountryCode.startsWith("+") ? defaultCountryCode.substring(1) : defaultCountryCode;
        if (cleaned.startsWith("00")) {
            cleaned = "+" + cleaned.substring(2);
        } else if (cleaned.startsWith("0") && !defaultCountryCode.isBlank()) {
            cleaned = defaultCountryCode + cleaned.substring(1);
        } else if (!cleaned.startsWith("+") && !ccDigits.isBlank()
                && cleaned.startsWith(ccDigits) && cleaned.length() >= ccDigits.length() + 9) {
            cleaned = "+" + cleaned;
        } else if (!cleaned.startsWith("+") && !defaultCountryCode.isBlank()) {
            cleaned = defaultCountryCode + cleaned;
        }
        String digits = cleaned.startsWith("+") ? cleaned.substring(1) : cleaned;
        if (!digits.matches("\\d{7,15}")) {
            return null;
        }
        return cleaned;
    }

    private String sanitizeError(String msg, String fallback) {
        String text = (msg == null || msg.isBlank()) ? fallback : msg;
        if (!webhookApiKey.isBlank()) {
            text = text.replace(webhookApiKey, "[REDACTED]");
        }
        if (!twilioAuthToken.isBlank()) {
            text = text.replace(twilioAuthToken, "[REDACTED]");
        }
        return text;
    }

    private static String formatSmsBody(String reference, String message) {
        String prefix = "[BiT UCSIRS URGENT" + (reference != null && !reference.isBlank() ? " · " + reference : "") + "] ";
        String text = prefix + message.trim();
        return text.length() > MAX_SMS_LENGTH ? text.substring(0, MAX_SMS_LENGTH - 3) + "..." : text;
    }

    private void record(String channel, String recipient, String recipientName,
                        String reference, String status, String detail) {
        if (tracker != null) {
            tracker.record(channel, recipient, recipientName, reference, status, detail);
        }
    }
}

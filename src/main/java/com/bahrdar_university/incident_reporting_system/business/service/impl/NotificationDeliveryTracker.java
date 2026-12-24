package com.bahrdar_university.incident_reporting_system.business.service.impl;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Thread-safe bounded ring buffer recording recent Email and SMS delivery attempts
 * for administrative visibility without requiring extra database tables.
 */
@Component
public class NotificationDeliveryTracker {

    private static final int MAX_RECORDS = 100;

    public record DeliveryRecord(
            String channel,
            String recipient,
            String recipientName,
            String reference,
            String status,
            String detail,
            LocalDateTime timestamp) {
    }

    private final Deque<DeliveryRecord> records = new ConcurrentLinkedDeque<>();

    public void record(String channel, String recipient, String recipientName,
                       String reference, String status, String detail) {
        String safeDetail = detail != null && detail.length() > 240 ? detail.substring(0, 237) + "..." : detail;
        records.addFirst(new DeliveryRecord(
                channel,
                recipient,
                recipientName,
                reference,
                status,
                safeDetail,
                LocalDateTime.now()));
        while (records.size() > MAX_RECORDS) {
            records.pollLast();
        }
    }

    public List<DeliveryRecord> recent(int limit) {
        int max = Math.min(Math.max(limit, 1), MAX_RECORDS);
        return records.stream().limit(max).toList();
    }
}

package com.bahrdar_university.incident_reporting_system.business.config;

import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISlaPolicyService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Periodically scans open incidents for SLA escalation thresholds and resolution breaches,
 * respecting the persisted admin toggle {@code SLA_MONITOR_ENABLED} and avoiding overlap.
 */
@Component
@ConditionalOnProperty(name = "ucsirs.sla.monitor-enabled", havingValue = "true", matchIfMissing = true)
public class SlaMonitorScheduler {

    private static final Logger log = LoggerFactory.getLogger(SlaMonitorScheduler.class);

    private final ISlaPolicyService slaPolicyService;
    private final ISystemSettingsService systemSettingsService;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public SlaMonitorScheduler(ISlaPolicyService slaPolicyService,
                               ISystemSettingsService systemSettingsService) {
        this.slaPolicyService = slaPolicyService;
        this.systemSettingsService = systemSettingsService;
    }

    @Scheduled(
            initialDelayString = "${ucsirs.sla.monitor-initial-delay-ms:${ucsirs.sla.monitor-interval-ms:300000}}",
            fixedDelayString = "${ucsirs.sla.monitor-interval-ms:300000}"
    )
    public void monitorSlaBreaches() {
        if (!running.compareAndSet(false, true)) {
            log.debug("SLA monitor execution skipped because a previous run is still active.");
            return;
        }
        try {
            if (!systemSettingsService.isSlaMonitorEnabled()) {
                log.debug("SLA monitor execution skipped because SLA_MONITOR_ENABLED is disabled.");
                return;
            }
            int notified = slaPolicyService.checkAndNotifyBreaches();
            if (notified > 0) {
                log.info("SLA monitor sent notifications for {} open incident(s).", notified);
            }
        } catch (Exception ex) {
            log.error("SLA monitor execution failed gracefully: {}", ex.getMessage(), ex);
        } finally {
            running.set(false);
        }
    }
}

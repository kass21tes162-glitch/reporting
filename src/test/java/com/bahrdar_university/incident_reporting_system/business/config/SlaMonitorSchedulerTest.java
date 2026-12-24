package com.bahrdar_university.incident_reporting_system.business.config;

import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISlaPolicyService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SlaMonitorSchedulerTest {

    @Mock
    private ISlaPolicyService slaPolicyService;

    @Mock
    private ISystemSettingsService systemSettingsService;

    @Test
    void skipsExecutionWhenSlaMonitorSettingIsDisabled() {
        when(systemSettingsService.isSlaMonitorEnabled()).thenReturn(false);
        SlaMonitorScheduler scheduler = new SlaMonitorScheduler(slaPolicyService, systemSettingsService);

        scheduler.monitorSlaBreaches();

        verify(systemSettingsService).isSlaMonitorEnabled();
        verify(slaPolicyService, never()).checkAndNotifyBreaches();
    }

    @Test
    void runsMonitoringWhenSettingIsEnabledAndRestoresAfterReEnabling() {
        when(systemSettingsService.isSlaMonitorEnabled()).thenReturn(false, true);
        when(slaPolicyService.checkAndNotifyBreaches()).thenReturn(2);
        SlaMonitorScheduler scheduler = new SlaMonitorScheduler(slaPolicyService, systemSettingsService);

        scheduler.monitorSlaBreaches();
        verify(slaPolicyService, never()).checkAndNotifyBreaches();

        scheduler.monitorSlaBreaches();
        verify(slaPolicyService, times(1)).checkAndNotifyBreaches();
    }

    @Test
    void scheduledAnnotationSetsInitialDelayToAvoidImmediateStartupSend() throws NoSuchMethodException {
        Method method = SlaMonitorScheduler.class.getMethod("monitorSlaBreaches");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.initialDelayString())
                .isEqualTo("${ucsirs.sla.monitor-initial-delay-ms:${ucsirs.sla.monitor-interval-ms:300000}}");
        assertThat(scheduled.fixedDelayString())
                .isEqualTo("${ucsirs.sla.monitor-interval-ms:300000}");
    }
}

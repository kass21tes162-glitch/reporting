package com.bahrdar_university.incident_reporting_system.business.service.impl;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpClientSupportTest {

    @Test
    void retriesTransientConnectExceptionAndSucceeds() throws Exception {
        AtomicInteger attempts = new AtomicInteger();

        String result = HttpClientSupport.retryOnConnectException("api.afromessage.com", () -> {
            if (attempts.incrementAndGet() == 1) {
                throw new ConnectException("Connection refused");
            }
            return "{\"acknowledge\":\"success\"}";
        });

        assertThat(result).contains("success");
        assertThat(attempts.get()).isEqualTo(2);
    }

    @Test
    void doesNotRetryNonConnectIoException() {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> HttpClientSupport.retryOnConnectException("api.afromessage.com", () -> {
            attempts.incrementAndGet();
            throw new IOException("Read timed out");
        }))
                .isInstanceOf(IOException.class)
                .hasMessage("Read timed out");

        assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    void rethrowsConnectExceptionAfterMaxAttempts() {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> HttpClientSupport.retryOnConnectException("api.afromessage.com", () -> {
            attempts.incrementAndGet();
            throw new ConnectException("Connection refused");
        }))
                .isInstanceOf(ConnectException.class)
                .hasMessage("Connection refused");

        assertThat(attempts.get()).isEqualTo(3);
    }
}

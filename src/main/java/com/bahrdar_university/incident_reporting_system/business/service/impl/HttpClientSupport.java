package com.bahrdar_university.incident_reporting_system.business.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Builds HttpClient instances that trust both the JVM default cacerts and, on Windows,
 * the Windows-ROOT certificate store so HTTPS gateways (e.g. AfroMessage, Google Apps Script)
 * validate cleanly without disabling TLS verification.
 */
final class HttpClientSupport {

    private static final Logger log = LoggerFactory.getLogger(HttpClientSupport.class);

    private static final int MAX_CONNECT_ATTEMPTS = 3;
    private static final long[] RETRY_DELAYS_MS = {300L, 800L};

    private HttpClientSupport() {
    }

    static HttpClient newHttpClient(Duration connectTimeout) {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NORMAL);
        SSLContext sslContext = buildCompositeSslContext();
        if (sslContext != null) {
            builder.sslContext(sslContext);
        }
        return builder.build();
    }

    @FunctionalInterface
    interface IoCall<T> {
        T execute() throws IOException, InterruptedException;
    }

    /**
     * Executes an HTTP request retrying only on transient {@link ConnectException} failures
     * (which happen before any request body is transmitted, so retrying is safe and avoids
     * duplicate SMS/email delivery on intermittent campus/firewall resets).
     */
    static <T> HttpResponse<T> sendWithConnectRetry(HttpClient client,
                                                    HttpRequest request,
                                                    HttpResponse.BodyHandler<T> handler)
            throws IOException, InterruptedException {
        return retryOnConnectException(request.uri().getHost(), () -> client.send(request, handler));
    }

    static <T> T retryOnConnectException(String targetHost, IoCall<T> call)
            throws IOException, InterruptedException {
        ConnectException last = null;
        for (int attempt = 1; attempt <= MAX_CONNECT_ATTEMPTS; attempt++) {
            try {
                return call.execute();
            } catch (ConnectException ex) {
                last = ex;
                if (attempt >= MAX_CONNECT_ATTEMPTS) {
                    break;
                }
                long delay = RETRY_DELAYS_MS[Math.min(attempt - 1, RETRY_DELAYS_MS.length - 1)];
                log.debug("Transient ConnectException to {} (attempt {}/{}), retrying in {}ms",
                        targetHost, attempt, MAX_CONNECT_ATTEMPTS, delay);
                Thread.sleep(delay);
            }
        }
        throw last;
    }

    static SSLContext buildCompositeSslContext() {
        try {
            List<X509TrustManager> managers = new ArrayList<>();
            addTrustManagers(managers, null);
            String os = System.getProperty("os.name", "");
            if (os.toLowerCase(java.util.Locale.ROOT).contains("win")) {
                try {
                    KeyStore winRoot = KeyStore.getInstance("Windows-ROOT");
                    winRoot.load(null, null);
                    addTrustManagers(managers, winRoot);
                } catch (Exception ex) {
                    log.debug("Windows-ROOT truststore unavailable: {}", ex.getMessage());
                }
            }
            if (managers.isEmpty()) {
                return null;
            }
            X509TrustManager composite = new CompositeX509TrustManager(managers);
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{composite}, null);
            return ctx;
        } catch (Exception ex) {
            log.warn("Falling back to default JVM SSLContext: {}", ex.getMessage());
            return null;
        }
    }

    private static void addTrustManagers(List<X509TrustManager> out, KeyStore ks) throws Exception {
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        for (TrustManager tm : tmf.getTrustManagers()) {
            if (tm instanceof X509TrustManager x509) {
                out.add(x509);
            }
        }
    }

    private static final class CompositeX509TrustManager implements X509TrustManager {
        private final List<X509TrustManager> delegates;
        private final X509Certificate[] issuers;

        private CompositeX509TrustManager(List<X509TrustManager> delegates) {
            this.delegates = delegates;
            this.issuers = delegates.stream()
                    .flatMap(d -> Arrays.stream(d.getAcceptedIssuers()))
                    .toArray(X509Certificate[]::new);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            CertificateException last = null;
            for (X509TrustManager tm : delegates) {
                try {
                    tm.checkClientTrusted(chain, authType);
                    return;
                } catch (CertificateException ex) {
                    last = ex;
                }
            }
            if (last != null) {
                throw last;
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            CertificateException last = null;
            for (X509TrustManager tm : delegates) {
                try {
                    tm.checkServerTrusted(chain, authType);
                    return;
                } catch (CertificateException ex) {
                    last = ex;
                }
            }
            if (last != null) {
                throw last;
            }
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return issuers.clone();
        }
    }
}

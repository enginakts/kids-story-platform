package com.kidstory.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** İstek sınırı, istemcinin uydurduğu X-Forwarded-For ile aşılamaz; güvenilen vekilin eklediği gerçek adres kullanılır. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(EmbeddedPostgresConfig.class)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.internal-proxies=${TRUSTED_PROXIES:127[.][0-9.]+|0:0:0:0:0:0:0:1|::1}",
        "app.security.ip-requests-per-minute=3"})
class TrustedProxyTests {

    @LocalServerPort int port;

    @Test
    void spoofedForwardedAddressDoesNotBypassTheLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(login("10.1.1." + i + ", 203.0.113.7")).isNotEqualTo(429);
        }
        // Vekil gerçek adresi en sona ekler: istemcinin başa yazdığı değer değişse de sayaç aynı kalır
        assertThat(login("198.51.100.99, 203.0.113.7")).isEqualTo(429);
        // Başka bir ziyaretçi etkilenmez
        assertThat(login("203.0.113.8")).isNotEqualTo(429);
    }

    private int login(String forwardedFor) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                    .header("Content-Type", "application/json").header("X-Forwarded-For", forwardedFor)
                    .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"yok@example.com\",\"password\":\"x\"}")).build(),
                    HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }
}

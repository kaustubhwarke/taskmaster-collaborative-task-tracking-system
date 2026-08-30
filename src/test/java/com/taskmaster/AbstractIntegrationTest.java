package com.taskmaster;

import com.taskmaster.auth.dto.RegisterRequest;
import com.taskmaster.auth.dto.TokenResponse;
import java.util.UUID;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for full-stack integration tests: boots the real Spring context against a real
 * PostgreSQL container (Flyway migrations run for real), not H2 — the schema uses Postgres-only
 * features (tsvector/GIN, jsonb) that an in-memory DB can't emulate.
 *
 * <p>The container is started eagerly in a static initializer — the "singleton container"
 * pattern — rather than via {@code @Testcontainers}/{@code @Container}. Multiple subclasses share
 * this one {@code static final} field (it's declared once, here, in the common superclass), but
 * JUnit's {@code @Container} lifecycle management is scoped per test class: it would stop the
 * container after each subclass's tests finish and restart a *new* one (new random port) for the
 * next subclass, while Spring's cached {@code ApplicationContext} — reused across these classes
 * because their configuration is identical — keeps pointing at the now-dead first container's
 * port. Every test after the first class would then fail with connection-refused errors that
 * never recover. Starting the container ourselves, once, sidesteps that entirely; Testcontainers'
 * Ryuk reaper still cleans it up at JVM exit regardless.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES;

    static {
        POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("taskmaster_test")
                .withUsername("taskmaster")
                .withPassword("taskmaster");
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @LocalServerPort
    protected int port;

    // The default JDK HttpURLConnection-based factory can't send PATCH and mishandles some 401
    // responses in streaming mode; Apache HttpClient 5 doesn't have either problem.
    protected TestRestTemplate restTemplate = new TestRestTemplate(new org.springframework.boot.web.client.RestTemplateBuilder()
            .requestFactory(() -> new HttpComponentsClientHttpRequestFactory(HttpClients.createDefault())));

    protected String baseUrl() {
        return "http://localhost:" + port + "/api/v1";
    }

    /**
     * Registers a fresh, uniquely-emailed user and returns the issued tokens — the common setup
     * step nearly every flow test needs.
     */
    protected TokenResponse registerUser(String label, String fullName) {
        String email = label + "-" + UUID.randomUUID() + "@example.com";
        return restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest(email, "SuperSecret123", fullName), TokenResponse.class).getBody();
    }

    protected HttpHeaders authHeaders(TokenResponse tokens) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokens.accessToken());
        return headers;
    }
}

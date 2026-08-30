package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.auth.dto.ChangePasswordRequest;
import com.taskmaster.auth.dto.LoginRequest;
import com.taskmaster.auth.dto.RefreshRequest;
import com.taskmaster.auth.dto.RegisterRequest;
import com.taskmaster.auth.dto.TokenResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class AuthFlowIntegrationTest extends AbstractIntegrationTest {

    @Test
    void login_succeedsWithCorrectCredentials() {
        String email = "login-ok-" + UUID.randomUUID() + "@example.com";
        restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest(email, "SuperSecret123", "Login Ok"), TokenResponse.class);

        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(baseUrl() + "/auth/login",
                new LoginRequest(email, "SuperSecret123"), TokenResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().accessToken()).isNotBlank();
    }

    @Test
    void register_rejectsDuplicateEmail() {
        String email = "dup-" + UUID.randomUUID() + "@example.com";
        restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest(email, "SuperSecret123", "First"), TokenResponse.class);

        ResponseEntity<String> second = restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest(email, "SuperSecret123", "Second"), String.class);

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void register_rejectsInvalidPayload() {
        ResponseEntity<String> response = restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest("not-an-email", "short", ""), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void refresh_rotatesTokenAndRejectsReuseOfOldToken() {
        TokenResponse initial = registerUser("refresh", "Refresh Tester");

        ResponseEntity<TokenResponse> refreshed = restTemplate.postForEntity(baseUrl() + "/auth/refresh",
                new RefreshRequest(initial.refreshToken()), TokenResponse.class);
        assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(refreshed.getBody().accessToken()).isNotEqualTo(initial.accessToken());

        ResponseEntity<String> reuseAttempt = restTemplate.postForEntity(baseUrl() + "/auth/refresh",
                new RefreshRequest(initial.refreshToken()), String.class);
        assertThat(reuseAttempt.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refresh_rejectsGarbageToken() {
        ResponseEntity<String> response = restTemplate.postForEntity(baseUrl() + "/auth/refresh",
                new RefreshRequest("not-a-real-token"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logout_revokesRefreshTokenSoItCanNoLongerBeUsed() {
        TokenResponse tokens = registerUser("logout", "Logout Tester");

        ResponseEntity<Void> logoutResponse = restTemplate.exchange(baseUrl() + "/auth/logout", HttpMethod.POST,
                new HttpEntity<>(new RefreshRequest(tokens.refreshToken())), Void.class);
        assertThat(logoutResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> refreshAfterLogout = restTemplate.postForEntity(baseUrl() + "/auth/refresh",
                new RefreshRequest(tokens.refreshToken()), String.class);
        assertThat(refreshAfterLogout.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logoutAll_revokesAllRefreshTokensForUser() {
        TokenResponse tokens = registerUser("logoutall", "LogoutAll Tester");

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/auth/logout-all", HttpMethod.POST,
                new HttpEntity<>(null, authHeaders(tokens)), Void.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> refreshAfterLogoutAll = restTemplate.postForEntity(baseUrl() + "/auth/refresh",
                new RefreshRequest(tokens.refreshToken()), String.class);
        assertThat(refreshAfterLogoutAll.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void accountLocksAfterFiveFailedLoginAttempts() {
        String email = "lockout-" + UUID.randomUUID() + "@example.com";
        restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest(email, "SuperSecret123", "Lockout Tester"), TokenResponse.class);

        for (int i = 0; i < 5; i++) {
            restTemplate.postForEntity(baseUrl() + "/auth/login", new LoginRequest(email, "WrongPassword"), String.class);
        }

        ResponseEntity<String> lockedAttempt = restTemplate.postForEntity(baseUrl() + "/auth/login",
                new LoginRequest(email, "SuperSecret123"), String.class);

        assertThat(lockedAttempt.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}

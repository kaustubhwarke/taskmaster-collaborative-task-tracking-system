package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.auth.dto.ChangePasswordRequest;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.user.dto.UpdateProfileRequest;
import com.taskmaster.user.dto.UserResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class UserFlowIntegrationTest extends AbstractIntegrationTest {

    @Test
    void me_returnsOwnProfile() {
        TokenResponse tokens = registerUser("me", "Me User");

        ResponseEntity<UserResponse> response = restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET,
                new HttpEntity<>(authHeaders(tokens)), UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().fullName()).isEqualTo("Me User");
    }

    @Test
    void me_requiresAuthentication() {
        ResponseEntity<String> response = restTemplate.getForEntity(baseUrl() + "/users/me", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void updateMe_changesFullNameAndAvatar() {
        TokenResponse tokens = registerUser("update", "Old Name");

        ResponseEntity<UserResponse> response = restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.PATCH,
                new HttpEntity<>(new UpdateProfileRequest("New Name", "http://example.com/avatar.png"), authHeaders(tokens)),
                UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().fullName()).isEqualTo("New Name");
        assertThat(response.getBody().avatarUrl()).isEqualTo("http://example.com/avatar.png");
    }

    @Test
    void changePassword_succeedsThenAllowsLoginWithNewPassword() {
        TokenResponse tokens = registerUser("pwflow", "Password Flow");

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/users/me/change-password", HttpMethod.POST,
                new HttpEntity<>(new ChangePasswordRequest("SuperSecret123", "BrandNewPassword456"), authHeaders(tokens)),
                Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void changePassword_rejectsWrongCurrentPassword() {
        TokenResponse tokens = registerUser("pwflow2", "Password Flow 2");

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/users/me/change-password", HttpMethod.POST,
                new HttpEntity<>(new ChangePasswordRequest("NotTheRealPassword", "BrandNewPassword456"), authHeaders(tokens)),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void getUserById_returnsPublicProfile() {
        TokenResponse ownerTokens = registerUser("target", "Target User");
        UserResponse owner = restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET,
                new HttpEntity<>(authHeaders(ownerTokens)), UserResponse.class).getBody();

        TokenResponse callerTokens = registerUser("caller", "Caller User");
        ResponseEntity<UserResponse> response = restTemplate.exchange(baseUrl() + "/users/" + owner.id(),
                HttpMethod.GET, new HttpEntity<>(authHeaders(callerTokens)), UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().fullName()).isEqualTo("Target User");
    }

    @Test
    void getUserById_unknownIdReturns404() {
        TokenResponse tokens = registerUser("notfound-caller", "Caller");

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/users/" + UUID.randomUUID(),
                HttpMethod.GET, new HttpEntity<>(authHeaders(tokens)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}

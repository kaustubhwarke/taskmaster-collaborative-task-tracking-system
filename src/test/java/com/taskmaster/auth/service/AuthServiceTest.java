package com.taskmaster.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.taskmaster.auth.domain.RefreshToken;
import com.taskmaster.auth.dto.ChangePasswordRequest;
import com.taskmaster.auth.dto.LoginRequest;
import com.taskmaster.auth.dto.RefreshRequest;
import com.taskmaster.auth.dto.RegisterRequest;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.auth.repository.RefreshTokenRepository;
import com.taskmaster.common.exception.BadRequestException;
import com.taskmaster.common.exception.ConflictException;
import com.taskmaster.common.exception.ForbiddenOperationException;
import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.common.exception.UnauthorizedException;
import com.taskmaster.security.JwtProperties;
import com.taskmaster.security.JwtTokenProvider;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.domain.UserStatus;
import com.taskmaster.user.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private JwtTokenProvider jwtTokenProvider;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final TokenHasher tokenHasher = new TokenHasher();
    private JwtProperties jwtProperties;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        jwtProperties = new JwtProperties();
        jwtProperties.setRefreshTokenTtlDays(30);
        authService = new AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtTokenProvider,
                tokenHasher, jwtProperties);
    }

    @Test
    void register_rejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        RegisterRequest request = new RegisterRequest("taken@example.com", "password1234", "Jane Doe");

        assertThatThrownBy(() -> authService.register(request)).isInstanceOf(ConflictException.class);
    }

    @Test
    void register_createsUserAndIssuesTokens() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(UUID.randomUUID());
            return user;
        });
        when(refreshTokenRepository.save(any())).thenAnswer(invocation -> {
            var token = invocation.getArgument(0, com.taskmaster.auth.domain.RefreshToken.class);
            token.setId(UUID.randomUUID());
            return token;
        });
        when(jwtTokenProvider.generateAccessToken(any(), any())).thenReturn("access-token");
        when(jwtTokenProvider.getAccessTokenTtlSeconds()).thenReturn(900L);

        TokenResponse response = authService.register(new RegisterRequest("new@example.com", "password1234", "Jane"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.expiresIn()).isEqualTo(900L);
    }

    @Test
    void login_rejectsWrongPassword() {
        User user = activeUser("jane@example.com", "correct-password");
        when(userRepository.findByEmailIgnoreCase("jane@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("jane@example.com", "wrong-password")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void login_rejectsUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "whatever")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void login_rejectsLockedAccount() {
        User user = activeUser("locked@example.com", "correct-password");
        user.setLockedUntil(Instant.now().plus(10, ChronoUnit.MINUTES));
        when(userRepository.findByEmailIgnoreCase("locked@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("locked@example.com", "correct-password")))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void login_rejectsDisabledAccount() {
        User user = activeUser("disabled@example.com", "correct-password");
        user.setStatus(UserStatus.DISABLED);
        when(userRepository.findByEmailIgnoreCase("disabled@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("disabled@example.com", "correct-password")))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void login_fifthFailedAttempt_locksAccount() {
        User user = activeUser("brute@example.com", "correct-password");
        user.setFailedLoginAttempts(4);
        when(userRepository.findByEmailIgnoreCase("brute@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("brute@example.com", "wrong")))
                .isInstanceOf(UnauthorizedException.class);

        assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(user.isLocked()).isTrue();
    }

    @Test
    void login_success_resetsFailedAttemptsAndIssuesTokens() {
        User user = activeUser("good@example.com", "correct-password");
        user.setFailedLoginAttempts(2);
        when(userRepository.findByEmailIgnoreCase("good@example.com")).thenReturn(Optional.of(user));
        stubTokenIssuance();

        TokenResponse response = authService.login(new LoginRequest("good@example.com", "correct-password"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void refresh_expiredButNotRevokedToken_revokesChainAndRejects() {
        User user = activeUser("expired@example.com", "pw");
        RefreshToken expired = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHasher.hash("expired-token"))
                .expiresAt(Instant.now().minus(1, ChronoUnit.DAYS))
                .revoked(false)
                .build();
        when(refreshTokenRepository.findByTokenHash(tokenHasher.hash("expired-token"))).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("expired-token")))
                .isInstanceOf(UnauthorizedException.class);

        org.mockito.Mockito.verify(refreshTokenRepository).revokeAllForUser(user.getId());
    }

    @Test
    void refresh_rejectsUnknownToken() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("garbage-token")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_revokedTokenReuse_revokesEntireChainAndRejects() {
        User user = activeUser("reuse@example.com", "pw");
        RefreshToken revoked = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHasher.hash("stale-token"))
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS))
                .revoked(true)
                .build();
        when(refreshTokenRepository.findByTokenHash(tokenHasher.hash("stale-token"))).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("stale-token")))
                .isInstanceOf(UnauthorizedException.class);

        org.mockito.Mockito.verify(refreshTokenRepository).revokeAllForUser(user.getId());
    }

    @Test
    void refresh_activeToken_rotatesAndIssuesNewTokens() {
        User user = activeUser("rotate@example.com", "pw");
        user.setId(UUID.randomUUID());
        RefreshToken active = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHasher.hash("current-token"))
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS))
                .revoked(false)
                .build();
        when(refreshTokenRepository.findByTokenHash(tokenHasher.hash("current-token"))).thenReturn(Optional.of(active));
        stubTokenIssuance();

        TokenResponse response = authService.refresh(new RefreshRequest("current-token"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(active.isRevoked()).isTrue();
    }

    @Test
    void logout_revokesMatchingToken() {
        User user = activeUser("logout@example.com", "pw");
        RefreshToken token = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHasher.hash("my-token"))
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS))
                .revoked(false)
                .build();
        when(refreshTokenRepository.findByTokenHash(tokenHasher.hash("my-token"))).thenReturn(Optional.of(token));

        authService.logout(new RefreshRequest("my-token"));

        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    void logout_withUnknownToken_isANoOp() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        authService.logout(new RefreshRequest("unknown-token"));

        org.mockito.Mockito.verify(refreshTokenRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void logoutAll_delegatesToRepository() {
        UUID userId = UUID.randomUUID();

        authService.logoutAll(userId);

        org.mockito.Mockito.verify(refreshTokenRepository).revokeAllForUser(userId);
    }

    @Test
    void changePassword_succeedsAndRevokesAllRefreshTokens() {
        UUID userId = UUID.randomUUID();
        User user = activeUser("pwchange@example.com", "old-password");
        user.setId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        authService.changePassword(userId, new ChangePasswordRequest("old-password", "new-password-123"));

        assertThat(passwordEncoder.matches("new-password-123", user.getPasswordHash())).isTrue();
        org.mockito.Mockito.verify(refreshTokenRepository).revokeAllForUser(userId);
    }

    @Test
    void changePassword_rejectsWrongCurrentPassword() {
        UUID userId = UUID.randomUUID();
        User user = activeUser("pwchange2@example.com", "old-password");
        user.setId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.changePassword(userId,
                new ChangePasswordRequest("totally-wrong", "new-password-123")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void changePassword_userNotFound_throwsResourceNotFound() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.changePassword(userId,
                new ChangePasswordRequest("x", "new-password-123")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private User activeUser(String email, String rawPassword) {
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .fullName("Test User")
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private void stubTokenIssuance() {
        when(refreshTokenRepository.save(any())).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            if (token.getId() == null) {
                token.setId(UUID.randomUUID());
            }
            return token;
        });
        when(jwtTokenProvider.generateAccessToken(any(), any())).thenReturn("access-token");
        when(jwtTokenProvider.getAccessTokenTtlSeconds()).thenReturn(900L);
    }
}

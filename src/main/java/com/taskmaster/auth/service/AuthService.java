package com.taskmaster.auth.service;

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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCKOUT_MINUTES = 15;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenHasher tokenHasher;
    private final JwtProperties jwtProperties;

    public TokenResponse register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("An account with this email already exists");
        }
        User user = User.builder()
                .email(request.email().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName())
                .status(UserStatus.ACTIVE)
                .build();
        user = userRepository.save(user);
        log.info("Registered new user id={}", user.getId());
        RawRefreshToken refreshToken = createRefreshToken(user);
        String accessToken = jwtTokenProvider.generateAccessToken(user.getId(), user.getEmail());
        return TokenResponse.of(accessToken, refreshToken.raw(), jwtTokenProvider.getAccessTokenTtlSeconds());
    }

    // Spring's default rollback policy rolls back the whole transaction on any unchecked
    // exception — which would silently undo registerFailedAttempt()'s save() below every time a
    // wrong password throws UnauthorizedException, making account lockout never actually engage.
    // noRollbackFor keeps that write durable while still letting the exception propagate.
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public TokenResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (user.isLocked()) {
            throw new ForbiddenOperationException("Account is temporarily locked due to too many failed login attempts");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            registerFailedAttempt(user);
            throw new UnauthorizedException("Invalid credentials");
        }

        if (!user.isActive()) {
            throw new ForbiddenOperationException("Account is disabled");
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        return issueTokens(user);
    }

    public TokenResponse refresh(RefreshRequest request) {
        String hash = tokenHasher.hash(request.refreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (!existing.isActive()) {
            // Reuse of a revoked/expired token is a strong signal of theft: revoke the whole chain.
            refreshTokenRepository.revokeAllForUser(existing.getUser().getId());
            throw new UnauthorizedException("Refresh token is no longer valid");
        }

        existing.setRevoked(true);
        User user = existing.getUser();
        RawRefreshToken next = createRefreshToken(user);
        existing.setReplacedById(next.entity().getId());
        refreshTokenRepository.save(existing);

        String accessToken = jwtTokenProvider.generateAccessToken(user.getId(), user.getEmail());
        return TokenResponse.of(accessToken, next.raw(), jwtTokenProvider.getAccessTokenTtlSeconds());
    }

    public void logout(RefreshRequest request) {
        String hash = tokenHasher.hash(request.refreshToken());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });
    }

    public void logoutAll(UUID userId) {
        refreshTokenRepository.revokeAllForUser(userId);
    }

    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(userId);
    }

    private void registerFailedAttempt(User user) {
        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);
        if (attempts >= MAX_FAILED_ATTEMPTS) {
            user.setLockedUntil(Instant.now().plus(LOCKOUT_MINUTES, ChronoUnit.MINUTES));
        }
        userRepository.save(user);
    }

    private TokenResponse issueTokens(User user) {
        RawRefreshToken refreshToken = createRefreshToken(user);
        String accessToken = jwtTokenProvider.generateAccessToken(user.getId(), user.getEmail());
        return TokenResponse.of(accessToken, refreshToken.raw(), jwtTokenProvider.getAccessTokenTtlSeconds());
    }

    private RawRefreshToken createRefreshToken(User user) {
        String raw = tokenHasher.generateRawToken();
        RefreshToken token = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHasher.hash(raw))
                .expiresAt(Instant.now().plus(jwtProperties.getRefreshTokenTtlDays(), ChronoUnit.DAYS))
                .revoked(false)
                .build();
        token = refreshTokenRepository.save(token);
        return new RawRefreshToken(token, raw);
    }

    /**
     * Pairs a persisted {@link RefreshToken} with the one-time raw value the client receives;
     * only the hash is ever stored, so the raw value must be threaded through the call stack.
     */
    private record RawRefreshToken(RefreshToken entity, String raw) {
    }
}

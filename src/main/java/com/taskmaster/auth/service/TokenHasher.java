package com.taskmaster.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

/**
 * Generates opaque refresh tokens and hashes them (SHA-256) before persistence, so the raw
 * token value — the only thing a client can present — never lives in the database.
 */
@Component
public class TokenHasher {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public String generateRawToken() {
        byte[] bytes = new byte[64];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hashed);
        } catch (NoSuchAlgorithmException ex) {
            // SHA-256 is a mandatory algorithm per the Java Cryptography Architecture Standard
            // Algorithm Names spec — guaranteed present on every conforming JVM. Unreachable in
            // real deployments; exists only because getInstance() declares a checked exception.
            // Exercised in tests via MessageDigest static mocking (TokenHasherTest).
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}

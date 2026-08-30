package com.taskmaster.user.dto;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String avatarUrl,
        Instant createdAt
) {
}

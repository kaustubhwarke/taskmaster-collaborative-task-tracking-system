package com.taskmaster.team.dto;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record TeamResponse(
        UUID id,
        String name,
        String slug,
        String description,
        UUID createdBy,
        Instant createdAt
) {
}

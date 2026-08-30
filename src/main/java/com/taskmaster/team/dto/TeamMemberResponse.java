package com.taskmaster.team.dto;

import com.taskmaster.team.domain.TeamRole;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record TeamMemberResponse(
        UUID userId,
        String fullName,
        String email,
        TeamRole role,
        Instant joinedAt
) {
}

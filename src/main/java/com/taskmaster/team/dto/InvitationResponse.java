package com.taskmaster.team.dto;

import com.taskmaster.team.domain.InvitationStatus;
import com.taskmaster.team.domain.TeamRole;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record InvitationResponse(
        UUID id,
        UUID teamId,
        String invitedEmail,
        // Exposed so the inviter can copy/share the accept link — there is no email-delivery
        // integration (see IMPLEMENTATION_PLAN.md), so this response is currently the only way
        // an invitation ever reaches its invitee. Revisit once email delivery exists.
        String token,
        TeamRole role,
        InvitationStatus status,
        Instant expiresAt
) {
}

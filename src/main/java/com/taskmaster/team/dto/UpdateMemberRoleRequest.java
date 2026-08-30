package com.taskmaster.team.dto;

import com.taskmaster.team.domain.TeamRole;
import jakarta.validation.constraints.NotNull;

public record UpdateMemberRoleRequest(@NotNull TeamRole role) {
}

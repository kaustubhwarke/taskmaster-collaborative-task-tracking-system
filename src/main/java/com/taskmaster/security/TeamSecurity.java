package com.taskmaster.security;

import com.taskmaster.common.config.CacheConfig;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.repository.TeamMembershipRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Team-scoped authorization checks, backed by a cache (see CacheConfig#TEAM_MEMBERSHIP) since
 * this is called on nearly every task/team/comment/attachment endpoint.
 */
@Component
@RequiredArgsConstructor
public class TeamSecurity {

    private final TeamMembershipRepository membershipRepository;

    @Cacheable(value = CacheConfig.TEAM_MEMBERSHIP, key = "#teamId + ':' + #userId")
    public Optional<TeamRole> roleOf(UUID teamId, UUID userId) {
        return membershipRepository.findByTeamIdAndUserId(teamId, userId).map(m -> m.getRole());
    }

    public boolean isMember(UUID teamId, Authentication authentication) {
        return roleOf(teamId, principalId(authentication)).isPresent();
    }

    public boolean isMemberById(UUID teamId, UUID userId) {
        return roleOf(teamId, userId).isPresent();
    }

    public boolean hasRole(UUID teamId, Authentication authentication, TeamRole minimumRole) {
        return roleOf(teamId, principalId(authentication))
                .map(role -> role.atLeast(minimumRole))
                .orElse(false);
    }

    public boolean hasRole(UUID teamId, UUID userId, TeamRole minimumRole) {
        return roleOf(teamId, userId).map(role -> role.atLeast(minimumRole)).orElse(false);
    }

    private UUID principalId(Authentication authentication) {
        if (authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal.getId();
        }
        throw new IllegalStateException("Unexpected principal type: " + authentication.getPrincipal());
    }
}

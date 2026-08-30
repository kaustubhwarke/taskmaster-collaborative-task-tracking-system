package com.taskmaster.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskmaster.team.domain.TeamMembership;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.repository.TeamMembershipRepository;
import com.taskmaster.user.domain.User;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class TeamSecurityTest {

    @Mock
    private TeamMembershipRepository membershipRepository;

    private TeamSecurity teamSecurity;

    private Authentication authenticationFor(UUID userId) {
        User user = User.builder().email("u@example.com").fullName("U").build();
        user.setId(userId);
        return new UsernamePasswordAuthenticationToken(new UserPrincipal(user), null);
    }

    @Test
    void roleOf_returnsRoleWhenMember() {
        teamSecurity = new TeamSecurity(membershipRepository);
        UUID teamId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TeamMembership membership = TeamMembership.builder().role(TeamRole.ADMIN).build();
        when(membershipRepository.findByTeamIdAndUserId(teamId, userId)).thenReturn(Optional.of(membership));

        assertThat(teamSecurity.roleOf(teamId, userId)).contains(TeamRole.ADMIN);
    }

    @Test
    void roleOf_returnsEmptyWhenNotMember() {
        teamSecurity = new TeamSecurity(membershipRepository);
        UUID teamId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(membershipRepository.findByTeamIdAndUserId(teamId, userId)).thenReturn(Optional.empty());

        assertThat(teamSecurity.roleOf(teamId, userId)).isEmpty();
    }

    @Test
    void isMember_trueWhenMembershipExists() {
        teamSecurity = new TeamSecurity(membershipRepository);
        UUID teamId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(membershipRepository.findByTeamIdAndUserId(teamId, userId))
                .thenReturn(Optional.of(TeamMembership.builder().role(TeamRole.MEMBER).build()));

        assertThat(teamSecurity.isMember(teamId, authenticationFor(userId))).isTrue();
    }

    @Test
    void isMemberById_falseWhenNoMembership() {
        teamSecurity = new TeamSecurity(membershipRepository);
        UUID teamId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(membershipRepository.findByTeamIdAndUserId(teamId, userId)).thenReturn(Optional.empty());

        assertThat(teamSecurity.isMemberById(teamId, userId)).isFalse();
    }

    @Test
    void hasRole_byAuthentication_respectsMinimumRank() {
        teamSecurity = new TeamSecurity(membershipRepository);
        UUID teamId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(membershipRepository.findByTeamIdAndUserId(teamId, userId))
                .thenReturn(Optional.of(TeamMembership.builder().role(TeamRole.MEMBER).build()));

        assertThat(teamSecurity.hasRole(teamId, authenticationFor(userId), TeamRole.ADMIN)).isFalse();
        assertThat(teamSecurity.hasRole(teamId, authenticationFor(userId), TeamRole.MEMBER)).isTrue();
    }

    @Test
    void hasRole_byUserId_falseWhenNotMember() {
        teamSecurity = new TeamSecurity(membershipRepository);
        UUID teamId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(membershipRepository.findByTeamIdAndUserId(teamId, userId)).thenReturn(Optional.empty());

        assertThat(teamSecurity.hasRole(teamId, userId, TeamRole.MEMBER)).isFalse();
    }

    @Test
    void unexpectedPrincipalType_throwsIllegalState() {
        teamSecurity = new TeamSecurity(membershipRepository);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn("not-a-user-principal");

        assertThatThrownBy(() -> teamSecurity.isMember(UUID.randomUUID(), authentication))
                .isInstanceOf(IllegalStateException.class);
    }
}

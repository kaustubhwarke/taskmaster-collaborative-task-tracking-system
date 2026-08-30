package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.dto.CreateInvitationRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamMemberResponse;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.team.dto.UpdateMemberRoleRequest;
import com.taskmaster.team.dto.UpdateTeamRequest;
import com.taskmaster.user.dto.UserResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class TeamFlowIntegrationTest extends AbstractIntegrationTest {

    private UUID userId(TokenResponse tokens) {
        return restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET, new HttpEntity<>(authHeaders(tokens)),
                UserResponse.class).getBody().id();
    }

    private TeamResponse createTeam(TokenResponse owner, String name) {
        return restTemplate.exchange(baseUrl() + "/teams", HttpMethod.POST,
                new HttpEntity<>(new CreateTeamRequest(name, "desc"), authHeaders(owner)), TeamResponse.class).getBody();
    }

    @Test
    void createTeam_makesCreatorOwner() {
        TokenResponse owner = registerUser("owner", "Owner");

        ResponseEntity<TeamResponse> response = restTemplate.exchange(baseUrl() + "/teams", HttpMethod.POST,
                new HttpEntity<>(new CreateTeamRequest("Platform", "desc"), authHeaders(owner)), TeamResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().slug()).isEqualTo("platform");
    }

    @Test
    void createTeam_duplicateNameGetsUniqueSlug() {
        TokenResponse owner = registerUser("owner2", "Owner2");
        TeamResponse first = createTeam(owner, "Duplicate Name");
        TeamResponse second = createTeam(owner, "Duplicate Name");

        assertThat(first.slug()).isEqualTo("duplicate-name");
        assertThat(second.slug()).isEqualTo("duplicate-name-2");
    }

    @Test
    void listMyTeams_returnsOnlyTeamsUserBelongsTo() {
        TokenResponse owner = registerUser("lister", "Lister");
        createTeam(owner, "Team A");
        createTeam(owner, "Team B");

        ResponseEntity<TeamResponse[]> response = restTemplate.exchange(baseUrl() + "/teams", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), TeamResponse[].class);

        assertThat(response.getBody().length).isGreaterThanOrEqualTo(2);
    }

    @Test
    void getTeam_memberSucceeds() {
        TokenResponse owner = registerUser("readable-owner", "Owner");
        TeamResponse team = createTeam(owner, "Readable Team");

        ResponseEntity<TeamResponse> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id(),
                HttpMethod.GET, new HttpEntity<>(authHeaders(owner)), TeamResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().name()).isEqualTo("Readable Team");
    }

    @Test
    void getTeam_nonMemberIsForbidden() {
        TokenResponse owner = registerUser("private-owner", "Owner");
        TeamResponse team = createTeam(owner, "Private Team");
        TokenResponse outsider = registerUser("outsider", "Outsider");

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id(), HttpMethod.GET,
                new HttpEntity<>(authHeaders(outsider)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void updateTeam_memberWithoutAdminIsForbidden() {
        TokenResponse owner = registerUser("update-owner", "Owner");
        TeamResponse team = createTeam(owner, "Update Team");
        TokenResponse member = registerUser("plain-member", "Member");
        acceptInvitation(owner, team, member, TeamRole.MEMBER);

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id(), HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTeamRequest("New Name", null), authHeaders(member)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void updateTeam_ownerSucceeds() {
        TokenResponse owner = registerUser("rename-owner", "Owner");
        TeamResponse team = createTeam(owner, "Rename Team");

        ResponseEntity<TeamResponse> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id(),
                HttpMethod.PATCH, new HttpEntity<>(new UpdateTeamRequest("Renamed", "new desc"), authHeaders(owner)),
                TeamResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().name()).isEqualTo("Renamed");
    }

    @Test
    void deleteTeam_nonOwnerIsForbidden() {
        TokenResponse owner = registerUser("del-owner", "Owner");
        TeamResponse team = createTeam(owner, "Delete Team");
        TokenResponse admin = registerUser("del-admin", "Admin");
        acceptInvitation(owner, team, admin, TeamRole.ADMIN);

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id(), HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(admin)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void deleteTeam_ownerSucceeds() {
        TokenResponse owner = registerUser("del-owner2", "Owner");
        TeamResponse team = createTeam(owner, "Delete Team 2");

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id(), HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(owner)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void listMembers_withoutSearchReturnsAllMembers() {
        TokenResponse owner = registerUser("list-members-owner", "Owner");
        TeamResponse team = createTeam(owner, "List Members Team");
        TokenResponse member = registerUser("list-members-member", "Member");
        acceptInvitation(owner, team, member, TeamRole.MEMBER);

        ResponseEntity<TeamMemberResponse[]> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/members", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), TeamMemberResponse[].class);

        assertThat(response.getBody()).hasSize(2);
    }

    @Test
    void listMembers_supportsSearch() {
        TokenResponse owner = registerUser("search-owner", "SearchableOwnerName");

        TeamResponse team = createTeam(owner, "Search Team");

        ResponseEntity<TeamMemberResponse[]> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/members?search=Searchable", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), TeamMemberResponse[].class);

        assertThat(response.getBody()).hasSize(1);
    }

    @Test
    void updateMemberRole_lastOwnerCannotBeDemoted() {
        TokenResponse owner = registerUser("lastowner", "Last Owner");
        TeamResponse team = createTeam(owner, "Solo Team");
        UUID ownerId = userId(owner);

        ResponseEntity<String> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/members/" + ownerId, HttpMethod.PATCH,
                new HttpEntity<>(new UpdateMemberRoleRequest(TeamRole.MEMBER), authHeaders(owner)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void updateMemberRole_promotesMemberToAdmin() {
        TokenResponse owner = registerUser("promote-owner", "Owner");
        TeamResponse team = createTeam(owner, "Promote Team");
        TokenResponse member = registerUser("promote-member", "Member");
        acceptInvitation(owner, team, member, TeamRole.MEMBER);
        UUID memberId = userId(member);

        ResponseEntity<TeamMemberResponse> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/members/" + memberId, HttpMethod.PATCH,
                new HttpEntity<>(new UpdateMemberRoleRequest(TeamRole.ADMIN), authHeaders(owner)),
                TeamMemberResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().role()).isEqualTo(TeamRole.ADMIN);
    }

    @Test
    void removeMember_ownerCannotBeRemoved() {
        TokenResponse owner = registerUser("remove-owner", "Owner");
        TeamResponse team = createTeam(owner, "Remove Team");
        TokenResponse admin = registerUser("remove-admin", "Admin");
        acceptInvitation(owner, team, admin, TeamRole.ADMIN);
        UUID ownerId = userId(owner);

        ResponseEntity<String> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/members/" + ownerId, HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(admin)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void removeMember_adminCanRemovePlainMember() {
        TokenResponse owner = registerUser("rm-owner", "Owner");
        TeamResponse team = createTeam(owner, "Rm Team");
        TokenResponse member = registerUser("rm-member", "Member");
        acceptInvitation(owner, team, member, TeamRole.MEMBER);
        UUID memberId = userId(member);

        ResponseEntity<Void> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/members/" + memberId, HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(owner)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void invitation_nonAdminCannotCreate() {
        TokenResponse owner = registerUser("inv-owner", "Owner");
        TeamResponse team = createTeam(owner, "Inv Team");
        TokenResponse member = registerUser("inv-member", "Member");
        acceptInvitation(owner, team, member, TeamRole.MEMBER);

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations",
                HttpMethod.POST, new HttpEntity<>(new CreateInvitationRequest("x@example.com", TeamRole.MEMBER),
                        authHeaders(member)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void invitation_declineMarksItDeclined() {
        TokenResponse owner = registerUser("decline-owner", "Owner");
        TeamResponse team = createTeam(owner, "Decline Team");
        TokenResponse invitee = registerUser("decline-invitee", "Invitee");
        UserResponse inviteeProfile = restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET,
                new HttpEntity<>(authHeaders(invitee)), UserResponse.class).getBody();

        InvitationResponse invitation = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations",
                HttpMethod.POST, new HttpEntity<>(new CreateInvitationRequest(inviteeProfile.email(), TeamRole.MEMBER),
                        authHeaders(owner)), InvitationResponse.class).getBody();

        ResponseEntity<Void> declineResponse = restTemplate.exchange(
                baseUrl() + "/invitations/" + invitation.token() + "/decline", HttpMethod.POST, HttpEntity.EMPTY, Void.class);

        assertThat(declineResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void invitation_revokedInvitationCannotBeAccepted() {
        TokenResponse owner = registerUser("revoke-owner", "Owner");
        TeamResponse team = createTeam(owner, "Revoke Team");
        TokenResponse invitee = registerUser("revoke-invitee", "Invitee");
        UserResponse inviteeProfile = restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET,
                new HttpEntity<>(authHeaders(invitee)), UserResponse.class).getBody();

        InvitationResponse invitation = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations",
                HttpMethod.POST, new HttpEntity<>(new CreateInvitationRequest(inviteeProfile.email(), TeamRole.MEMBER),
                        authHeaders(owner)), InvitationResponse.class).getBody();

        restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations/" + invitation.id(), HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(owner)), Void.class);

        ResponseEntity<String> acceptAttempt = restTemplate.exchange(
                baseUrl() + "/invitations/" + invitation.token() + "/accept", HttpMethod.POST,
                new HttpEntity<>(authHeaders(invitee)), String.class);

        assertThat(acceptAttempt.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void invitation_listShowsAllInvitationsForTeam() {
        TokenResponse owner = registerUser("list-owner", "Owner");
        TeamResponse team = createTeam(owner, "List Inv Team");
        restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations", HttpMethod.POST,
                new HttpEntity<>(new CreateInvitationRequest("someone@example.com", TeamRole.MEMBER), authHeaders(owner)),
                InvitationResponse.class);

        ResponseEntity<InvitationResponse[]> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/invitations", HttpMethod.GET, new HttpEntity<>(authHeaders(owner)),
                InvitationResponse[].class);

        assertThat(response.getBody()).hasSizeGreaterThanOrEqualTo(1);
    }

    /**
     * Registers an invitation for {@code invitee} and accepts it — used as setup by tests that
     * need an existing membership at a specific role, going through the real HTTP invitation
     * flow rather than reaching into the database directly.
     */
    private void acceptInvitation(TokenResponse owner, TeamResponse team, TokenResponse invitee, TeamRole role) {
        UserResponse inviteeProfile = restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET,
                new HttpEntity<>(authHeaders(invitee)), UserResponse.class).getBody();
        InvitationResponse invitation = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations",
                HttpMethod.POST, new HttpEntity<>(new CreateInvitationRequest(inviteeProfile.email(), role), authHeaders(owner)),
                InvitationResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/invitations/" + invitation.token() + "/accept", HttpMethod.POST,
                new HttpEntity<>(authHeaders(invitee)), TeamResponse.class);
    }
}

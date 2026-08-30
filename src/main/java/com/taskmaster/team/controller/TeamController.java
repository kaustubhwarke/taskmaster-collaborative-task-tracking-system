package com.taskmaster.team.controller;

import com.taskmaster.security.RequireTeamRole;
import com.taskmaster.security.UserPrincipal;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.dto.CreateInvitationRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamMemberResponse;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.team.dto.UpdateMemberRoleRequest;
import com.taskmaster.team.dto.UpdateTeamRequest;
import com.taskmaster.team.service.TeamService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/teams")
@RequiredArgsConstructor
public class TeamController {

    private final TeamService teamService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TeamResponse createTeam(@AuthenticationPrincipal UserPrincipal principal,
                                    @Valid @RequestBody CreateTeamRequest request) {
        return teamService.createTeam(principal.getId(), request);
    }

    @GetMapping
    public List<TeamResponse> listMyTeams(@AuthenticationPrincipal UserPrincipal principal) {
        return teamService.listForUser(principal.getId());
    }

    @GetMapping("/{teamId}")
    @PreAuthorize("@teamSecurity.isMember(#teamId, authentication)")
    public TeamResponse getTeam(@PathVariable UUID teamId) {
        return teamService.getTeam(teamId);
    }

    @PatchMapping("/{teamId}")
    @RequireTeamRole(min = TeamRole.ADMIN)
    public TeamResponse updateTeam(@PathVariable UUID teamId, @Valid @RequestBody UpdateTeamRequest request) {
        return teamService.updateTeam(teamId, request);
    }

    @DeleteMapping("/{teamId}")
    @RequireTeamRole(min = TeamRole.OWNER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTeam(@PathVariable UUID teamId) {
        teamService.deleteTeam(teamId);
    }

    @GetMapping("/{teamId}/members")
    @PreAuthorize("@teamSecurity.isMember(#teamId, authentication)")
    public List<TeamMemberResponse> listMembers(@PathVariable UUID teamId,
                                                  @RequestParam(required = false) String search) {
        return teamService.listMembers(teamId, search);
    }

    @PatchMapping("/{teamId}/members/{userId}")
    @RequireTeamRole(min = TeamRole.OWNER)
    public TeamMemberResponse updateMemberRole(@PathVariable UUID teamId, @PathVariable UUID userId,
                                                 @Valid @RequestBody UpdateMemberRoleRequest request) {
        return teamService.updateMemberRole(teamId, userId, request.role());
    }

    @DeleteMapping("/{teamId}/members/{userId}")
    @RequireTeamRole(min = TeamRole.ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@AuthenticationPrincipal UserPrincipal principal,
                               @PathVariable UUID teamId, @PathVariable UUID userId) {
        teamService.removeMember(teamId, userId, principal.getId());
    }

    @PostMapping("/{teamId}/invitations")
    @RequireTeamRole(min = TeamRole.ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse createInvitation(@AuthenticationPrincipal UserPrincipal principal,
                                                  @PathVariable UUID teamId,
                                                  @Valid @RequestBody CreateInvitationRequest request) {
        return teamService.createInvitation(teamId, principal.getId(), request);
    }

    @GetMapping("/{teamId}/invitations")
    @RequireTeamRole(min = TeamRole.ADMIN)
    public List<InvitationResponse> listInvitations(@PathVariable UUID teamId) {
        return teamService.listInvitations(teamId);
    }

    @DeleteMapping("/{teamId}/invitations/{invitationId}")
    @RequireTeamRole(min = TeamRole.ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeInvitation(@PathVariable UUID teamId, @PathVariable UUID invitationId) {
        teamService.revokeInvitation(invitationId);
    }
}

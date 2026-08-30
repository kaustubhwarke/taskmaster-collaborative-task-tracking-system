package com.taskmaster.team.service;

import com.taskmaster.common.config.CacheConfig;
import com.taskmaster.common.exception.ConflictException;
import com.taskmaster.common.exception.ForbiddenOperationException;
import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.common.util.SlugUtils;
import com.taskmaster.event.TeamMembershipChangedEvent;
import com.taskmaster.event.TeamUpdatedEvent;
import com.taskmaster.team.domain.InvitationStatus;
import com.taskmaster.team.domain.Team;
import com.taskmaster.team.domain.TeamInvitation;
import com.taskmaster.team.domain.TeamMembership;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.dto.CreateInvitationRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamMemberResponse;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.team.dto.UpdateTeamRequest;
import com.taskmaster.team.mapper.TeamMapper;
import com.taskmaster.team.repository.TeamInvitationRepository;
import com.taskmaster.team.repository.TeamMembershipRepository;
import com.taskmaster.team.repository.TeamRepository;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class TeamService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final TeamRepository teamRepository;
    private final TeamMembershipRepository membershipRepository;
    private final TeamInvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final TeamMapper teamMapper;
    private final ApplicationEventPublisher eventPublisher;

    public TeamResponse createTeam(UUID ownerId, CreateTeamRequest request) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User", ownerId));

        String slug = uniqueSlug(request.name());
        Team team = Team.builder()
                .name(request.name())
                .slug(slug)
                .description(request.description())
                .createdBy(owner)
                .build();
        team = teamRepository.save(team);

        TeamMembership ownerMembership = TeamMembership.builder()
                .team(team)
                .user(owner)
                .role(TeamRole.OWNER)
                .joinedAt(Instant.now())
                .build();
        membershipRepository.save(ownerMembership);
        eventPublisher.publishEvent(new TeamMembershipChangedEvent(team.getId(), ownerId));

        return teamMapper.toResponse(team);
    }

    @Transactional(readOnly = true)
    public List<TeamResponse> listForUser(UUID userId) {
        return teamRepository.findAllForUser(userId).stream().map(teamMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(value = CacheConfig.TEAM_DETAILS, key = "#teamId")
    public TeamResponse getTeam(UUID teamId) {
        return teamMapper.toResponse(getTeamOrThrow(teamId));
    }

    public TeamResponse updateTeam(UUID teamId, UpdateTeamRequest request) {
        Team team = getTeamOrThrow(teamId);
        if (request.name() != null && !request.name().isBlank()) {
            team.setName(request.name());
        }
        if (request.description() != null) {
            team.setDescription(request.description());
        }
        team = teamRepository.save(team);
        eventPublisher.publishEvent(new TeamUpdatedEvent(teamId));
        return teamMapper.toResponse(team);
    }

    public void deleteTeam(UUID teamId) {
        Team team = getTeamOrThrow(teamId);
        teamRepository.delete(team);
        eventPublisher.publishEvent(new TeamUpdatedEvent(teamId));
    }

    @Transactional(readOnly = true)
    public List<TeamMemberResponse> listMembers(UUID teamId, String search) {
        List<TeamMembership> members = (search == null || search.isBlank())
                ? membershipRepository.findByTeamId(teamId)
                : membershipRepository.searchMembers(teamId, search);
        return members.stream().map(teamMapper::toMemberResponse).toList();
    }

    public TeamMemberResponse updateMemberRole(UUID teamId, UUID targetUserId, TeamRole newRole) {
        TeamMembership membership = membershipRepository.findByTeamIdAndUserId(teamId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Team membership", targetUserId));
        if (membership.getRole() == TeamRole.OWNER && newRole != TeamRole.OWNER) {
            long ownerCount = membershipRepository.countByTeamIdAndRole(teamId, TeamRole.OWNER);
            if (ownerCount <= 1) {
                throw new ConflictException("A team must always have at least one owner");
            }
        }
        membership.setRole(newRole);
        membershipRepository.save(membership);
        eventPublisher.publishEvent(new TeamMembershipChangedEvent(teamId, targetUserId));
        return teamMapper.toMemberResponse(membership);
    }

    public void removeMember(UUID teamId, UUID targetUserId, UUID requestedBy) {
        TeamMembership membership = membershipRepository.findByTeamIdAndUserId(teamId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Team membership", targetUserId));
        if (membership.getRole() == TeamRole.OWNER) {
            throw new ForbiddenOperationException("The team owner cannot be removed; transfer ownership first");
        }
        membershipRepository.delete(membership);
        eventPublisher.publishEvent(new TeamMembershipChangedEvent(teamId, targetUserId));
    }

    public InvitationResponse createInvitation(UUID teamId, UUID invitedById, CreateInvitationRequest request) {
        Team team = getTeamOrThrow(teamId);
        User invitedBy = userRepository.findById(invitedById)
                .orElseThrow(() -> new ResourceNotFoundException("User", invitedById));

        TeamInvitation invitation = TeamInvitation.builder()
                .team(team)
                .invitedEmail(request.email().toLowerCase())
                .invitedBy(invitedBy)
                .token(generateToken())
                .role(request.role())
                .status(InvitationStatus.PENDING)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();
        invitation = invitationRepository.save(invitation);
        return teamMapper.toInvitationResponse(invitation);
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> listInvitations(UUID teamId) {
        return invitationRepository.findByTeamId(teamId).stream().map(teamMapper::toInvitationResponse).toList();
    }

    public void revokeInvitation(UUID invitationId) {
        TeamInvitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));
        invitation.setStatus(InvitationStatus.REVOKED);
        invitationRepository.save(invitation);
    }

    public TeamResponse acceptInvitation(String token, UUID userId) {
        TeamInvitation invitation = invitationRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", token));
        if (invitation.getStatus() != InvitationStatus.PENDING || invitation.isExpired()) {
            throw new ConflictException("This invitation is no longer valid");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));

        if (!membershipRepository.existsByTeamIdAndUserId(invitation.getTeam().getId(), userId)) {
            TeamMembership membership = TeamMembership.builder()
                    .team(invitation.getTeam())
                    .user(user)
                    .role(invitation.getRole())
                    .joinedAt(Instant.now())
                    .build();
            membershipRepository.save(membership);
            eventPublisher.publishEvent(new TeamMembershipChangedEvent(invitation.getTeam().getId(), userId));
        }
        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitationRepository.save(invitation);
        return teamMapper.toResponse(invitation.getTeam());
    }

    public void declineInvitation(String token) {
        TeamInvitation invitation = invitationRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", token));
        invitation.setStatus(InvitationStatus.DECLINED);
        invitationRepository.save(invitation);
    }

    private Team getTeamOrThrow(UUID teamId) {
        return teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team", teamId));
    }

    private String uniqueSlug(String name) {
        String base = SlugUtils.slugify(name);
        String candidate = base;
        int suffix = 1;
        while (teamRepository.existsBySlug(candidate)) {
            candidate = base + "-" + (++suffix);
        }
        return candidate;
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

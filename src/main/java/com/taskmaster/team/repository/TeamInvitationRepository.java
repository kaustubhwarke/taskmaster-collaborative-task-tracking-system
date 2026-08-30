package com.taskmaster.team.repository;

import com.taskmaster.team.domain.TeamInvitation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamInvitationRepository extends JpaRepository<TeamInvitation, UUID> {

    Optional<TeamInvitation> findByToken(String token);

    List<TeamInvitation> findByTeamId(UUID teamId);
}

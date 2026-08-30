package com.taskmaster.team.repository;

import com.taskmaster.team.domain.TeamMembership;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeamMembershipRepository extends JpaRepository<TeamMembership, UUID> {

    Optional<TeamMembership> findByTeamIdAndUserId(UUID teamId, UUID userId);

    boolean existsByTeamIdAndUserId(UUID teamId, UUID userId);

    List<TeamMembership> findByTeamId(UUID teamId);

    @Query("select tm from TeamMembership tm where tm.team.id = :teamId "
            + "and (lower(tm.user.fullName) like lower(concat('%', :search, '%')) "
            + "or lower(tm.user.email) like lower(concat('%', :search, '%')))")
    List<TeamMembership> searchMembers(@Param("teamId") UUID teamId, @Param("search") String search);

    long countByTeamIdAndRole(UUID teamId, com.taskmaster.team.domain.TeamRole role);
}

package com.taskmaster.team.repository;

import com.taskmaster.team.domain.Team;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeamRepository extends JpaRepository<Team, UUID> {

    boolean existsBySlug(String slug);

    Optional<Team> findBySlug(String slug);

    @Query("select tm.team from TeamMembership tm where tm.user.id = :userId order by tm.team.createdAt desc")
    List<Team> findAllForUser(@Param("userId") UUID userId);
}

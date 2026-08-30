package com.taskmaster.security;

import com.taskmaster.team.domain.TeamRole;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declarative team-scoped authorization: annotate a controller/service method whose parameters
 * include a {@code UUID} named {@code teamId} (override with {@link #teamIdParam()}), and
 * {@code TeamRoleAuthorizationAspect} enforces the caller holds at least {@link #min()} in that
 * team before the method body runs. Keeps authorization out of business logic
 * (Chain-of-Responsibility: JWT filter -> this aspect -> method body).
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RequireTeamRole {

    TeamRole min();

    String teamIdParam() default "teamId";
}

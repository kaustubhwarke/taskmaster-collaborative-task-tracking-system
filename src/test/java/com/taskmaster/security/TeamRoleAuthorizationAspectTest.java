package com.taskmaster.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskmaster.common.exception.ForbiddenOperationException;
import com.taskmaster.team.domain.TeamRole;
import java.lang.reflect.Method;
import java.util.UUID;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class TeamRoleAuthorizationAspectTest {

    @Mock
    private TeamSecurity teamSecurity;
    @Mock
    private ProceedingJoinPoint joinPoint;
    @Mock
    private MethodSignature signature;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    static class TargetFixture {
        void doSomething(UUID teamId) {
        }
    }

    @Test
    void enforce_proceedsWhenCallerHasRequiredRole() throws Throwable {
        TeamRoleAuthorizationAspect aspect = new TeamRoleAuthorizationAspect(teamSecurity);
        UUID teamId = UUID.randomUUID();
        Method method = TargetFixture.class.getDeclaredMethod("doSomething", UUID.class);
        when(signature.getMethod()).thenReturn(method);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(new Object[]{teamId});
        when(joinPoint.proceed()).thenReturn("ok");
        authenticateAs(UUID.randomUUID());
        when(teamSecurity.hasRole(eqTeam(teamId), org.mockito.ArgumentMatchers.any(org.springframework.security.core.Authentication.class), org.mockito.ArgumentMatchers.eq(TeamRole.ADMIN)))
                .thenReturn(true);

        RequireTeamRole annotation = requireTeamRole(TeamRole.ADMIN, "teamId");
        Object result = aspect.enforce(joinPoint, annotation);

        assertThat(result).isEqualTo("ok");
    }

    @Test
    void enforce_throwsForbiddenWhenCallerLacksRole() throws Throwable {
        TeamRoleAuthorizationAspect aspect = new TeamRoleAuthorizationAspect(teamSecurity);
        UUID teamId = UUID.randomUUID();
        Method method = TargetFixture.class.getDeclaredMethod("doSomething", UUID.class);
        when(signature.getMethod()).thenReturn(method);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(new Object[]{teamId});
        authenticateAs(UUID.randomUUID());
        when(teamSecurity.hasRole(org.mockito.ArgumentMatchers.eq(teamId), org.mockito.ArgumentMatchers.any(org.springframework.security.core.Authentication.class),
                org.mockito.ArgumentMatchers.eq(TeamRole.ADMIN))).thenReturn(false);

        RequireTeamRole annotation = requireTeamRole(TeamRole.ADMIN, "teamId");

        assertThatThrownBy(() -> aspect.enforce(joinPoint, annotation)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void enforce_throwsForbiddenWhenUnauthenticated() throws Throwable {
        TeamRoleAuthorizationAspect aspect = new TeamRoleAuthorizationAspect(teamSecurity);
        UUID teamId = UUID.randomUUID();
        Method method = TargetFixture.class.getDeclaredMethod("doSomething", UUID.class);
        when(signature.getMethod()).thenReturn(method);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(new Object[]{teamId});
        SecurityContextHolder.clearContext();

        RequireTeamRole annotation = requireTeamRole(TeamRole.ADMIN, "teamId");

        assertThatThrownBy(() -> aspect.enforce(joinPoint, annotation)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void enforce_throwsIllegalStateWhenTeamIdParamCannotBeResolved() throws Throwable {
        TeamRoleAuthorizationAspect aspect = new TeamRoleAuthorizationAspect(teamSecurity);
        Method method = TargetFixture.class.getDeclaredMethod("doSomething", UUID.class);
        when(signature.getMethod()).thenReturn(method);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(new Object[]{UUID.randomUUID()});

        RequireTeamRole annotation = requireTeamRole(TeamRole.ADMIN, "noSuchParam");

        assertThatThrownBy(() -> aspect.enforce(joinPoint, annotation)).isInstanceOf(IllegalStateException.class);
    }

    private void authenticateAs(UUID userId) {
        var user = com.taskmaster.user.domain.User.builder().email("u@example.com").fullName("U").build();
        user.setId(userId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(user), null));
    }

    private UUID eqTeam(UUID teamId) {
        return org.mockito.ArgumentMatchers.eq(teamId);
    }

    private RequireTeamRole requireTeamRole(TeamRole min, String teamIdParam) {
        return new RequireTeamRole() {
            @Override
            public TeamRole min() {
                return min;
            }

            @Override
            public String teamIdParam() {
                return teamIdParam;
            }

            @Override
            public Class<? extends java.lang.annotation.Annotation> annotationType() {
                return RequireTeamRole.class;
            }
        };
    }
}

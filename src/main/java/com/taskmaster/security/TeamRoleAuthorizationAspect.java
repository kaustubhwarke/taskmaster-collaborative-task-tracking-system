package com.taskmaster.security;

import com.taskmaster.common.exception.ForbiddenOperationException;
import java.lang.reflect.Method;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Aspect
@Component
@RequiredArgsConstructor
public class TeamRoleAuthorizationAspect {

    private final TeamSecurity teamSecurity;
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    @Around("@annotation(requireTeamRole)")
    public Object enforce(ProceedingJoinPoint joinPoint, RequireTeamRole requireTeamRole) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String[] paramNames = parameterNameDiscoverer.getParameterNames(method);
        Object[] args = joinPoint.getArgs();

        UUID teamId = null;
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length; i++) {
                if (requireTeamRole.teamIdParam().equals(paramNames[i]) && args[i] instanceof UUID uuid) {
                    teamId = uuid;
                    break;
                }
            }
        }
        if (teamId == null) {
            throw new IllegalStateException(
                    "@RequireTeamRole on " + method + " could not resolve a UUID parameter named '"
                            + requireTeamRole.teamIdParam() + "'");
        }

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !teamSecurity.hasRole(teamId, authentication, requireTeamRole.min())) {
            throw new ForbiddenOperationException(
                    "Requires at least " + requireTeamRole.min() + " role in team " + teamId);
        }

        return joinPoint.proceed();
    }
}

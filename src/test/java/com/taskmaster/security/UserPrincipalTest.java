package com.taskmaster.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.user.domain.GlobalRole;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.domain.UserStatus;
import org.junit.jupiter.api.Test;

/**
 * UserPrincipal implements the UserDetails contract required by CustomUserDetailsService, even
 * though this app's custom JWT flow (see SecurityConfig) never routes through Spring Security's
 * AuthenticationManager/DaoAuthenticationProvider machinery that would normally call these
 * methods — so they're verified directly here instead.
 */
class UserPrincipalTest {

    private User activeUser() {
        User user = User.builder()
                .email("jane@example.com")
                .passwordHash("hashed-password")
                .fullName("Jane")
                .status(UserStatus.ACTIVE)
                .globalRole(GlobalRole.USER)
                .build();
        user.setId(java.util.UUID.randomUUID());
        return user;
    }

    @Test
    void exposesEmailAsUsernameAndPasswordHash() {
        UserPrincipal principal = new UserPrincipal(activeUser());

        assertThat(principal.getUsername()).isEqualTo("jane@example.com");
        assertThat(principal.getPassword()).isEqualTo("hashed-password");
    }

    @Test
    void authoritiesReflectGlobalRole() {
        User user = activeUser();
        user.setGlobalRole(GlobalRole.SYSTEM_ADMIN);

        UserPrincipal principal = new UserPrincipal(user);

        assertThat(principal.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_SYSTEM_ADMIN");
    }

    @Test
    void accountStatusFlagsAreAlwaysNonExpiredAndNonLocked() {
        UserPrincipal principal = new UserPrincipal(activeUser());

        assertThat(principal.isAccountNonExpired()).isTrue();
        assertThat(principal.isAccountNonLocked()).isTrue();
        assertThat(principal.isCredentialsNonExpired()).isTrue();
    }

    @Test
    void isEnabled_reflectsActiveUserStatus() {
        User active = activeUser();
        assertThat(new UserPrincipal(active).isEnabled()).isTrue();

        User disabled = activeUser();
        disabled.setStatus(UserStatus.DISABLED);
        assertThat(new UserPrincipal(disabled).isEnabled()).isFalse();
    }
}

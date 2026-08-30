package com.taskmaster.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    private CustomUserDetailsService service;

    @Test
    void loadUserByUsername_returnsPrincipalWhenFound() {
        service = new CustomUserDetailsService(userRepository);
        User user = User.builder().email("jane@example.com").fullName("Jane").build();
        user.setId(UUID.randomUUID());
        when(userRepository.findByEmailIgnoreCase("jane@example.com")).thenReturn(Optional.of(user));

        var details = service.loadUserByUsername("jane@example.com");

        assertThat(details.getUsername()).isEqualTo("jane@example.com");
    }

    @Test
    void loadUserByUsername_throwsWhenNotFound() {
        service = new CustomUserDetailsService(userRepository);
        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("missing@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void loadUserById_returnsPrincipalWhenFound() {
        service = new CustomUserDetailsService(userRepository);
        UUID id = UUID.randomUUID();
        User user = User.builder().email("jane@example.com").fullName("Jane").build();
        user.setId(id);
        when(userRepository.findById(id)).thenReturn(Optional.of(user));

        var details = service.loadUserById(id);

        assertThat(details.getUsername()).isEqualTo("jane@example.com");
    }

    @Test
    void loadUserById_throwsWhenNotFound() {
        service = new CustomUserDetailsService(userRepository);
        UUID id = UUID.randomUUID();
        when(userRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserById(id)).isInstanceOf(UsernameNotFoundException.class);
    }
}

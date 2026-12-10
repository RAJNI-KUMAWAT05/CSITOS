package com.csitos.auth.service;

import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private AdminBootstrapRunner runnerWithEnv(Map<String, String> env) {
        return new AdminBootstrapRunner(userRepository, passwordEncoder) {
            @Override
            protected String readEnv(String name) {
                return env.getOrDefault(name, "");
            }
        };
    }

    @Test
    void doesNothingWhenBootstrapDisabled() {
        AdminBootstrapRunner runner = runnerWithEnv(Map.of());
        runner.run(new DefaultApplicationArguments());
        verifyNoInteractions(userRepository);
    }

    @Test
    void createsAdminWithBcryptWhenEnvFlagEnabledAndNoAdminExists() {
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("admin@college.edu")).thenReturn(false);

        AdminBootstrapRunner runner = runnerWithEnv(Map.of(
                "CSITOS_BOOTSTRAP_ADMIN_ENABLED", "true",
                "CSITOS_BOOTSTRAP_ADMIN_NAME", "Dept Admin",
                "CSITOS_BOOTSTRAP_ADMIN_EMAIL", "Admin@College.edu",
                "CSITOS_BOOTSTRAP_ADMIN_PASSWORD", "StrongPass!2026"
        ));
        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        User saved = captor.getValue();
        assertEquals("Dept Admin", saved.getFullName());
        assertEquals("admin@college.edu", saved.getEmail());
        assertEquals(Role.ADMIN, saved.getRole());
        assertTrue(passwordEncoder.matches("StrongPass!2026", saved.getPassword()));
    }

    @Test
    void skipsSafelyOnRestartWhenAdminAlreadyExists() {
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);

        AdminBootstrapRunner runner = runnerWithEnv(Map.of(
                "CSITOS_BOOTSTRAP_ADMIN_ENABLED", "true",
                "CSITOS_BOOTSTRAP_ADMIN_NAME", "Dept Admin",
                "CSITOS_BOOTSTRAP_ADMIN_EMAIL", "admin@college.edu",
                "CSITOS_BOOTSTRAP_ADMIN_PASSWORD", "StrongPass!2026"
        ));
        assertDoesNotThrow(() -> runner.run(new DefaultApplicationArguments()));
        verify(userRepository, never()).saveAndFlush(any());
    }
}

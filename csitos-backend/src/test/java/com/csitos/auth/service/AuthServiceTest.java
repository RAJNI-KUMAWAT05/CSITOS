package com.csitos.auth.service;

import com.csitos.auth.dto.RegisterRequest;
import com.csitos.auth.dto.LoginRequest;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    @Test
    void loginResolvesProvisionedAccountWithoutEmailCaseMismatch() {
        UserRepository repository = mock(UserRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        JwtService jwtService = mock(JwtService.class);
        AuthService service = new AuthService(repository, encoder, jwtService);
        User faculty = new User("Faculty User", "Faculty@Example.com",
                encoder.encode("secure-password"), Role.FACULTY);
        when(repository.findByEmailIgnoreCase("faculty@example.com")).thenReturn(java.util.Optional.of(faculty));
        when(jwtService.generateToken(faculty)).thenReturn("signed-token");
        LoginRequest request = new LoginRequest();
        request.setEmail("faculty@example.com");
        request.setPassword("secure-password");

        var response = service.login(request);

        assertEquals("FACULTY", response.getRole());
        assertEquals("signed-token", response.getToken());
        verify(repository).findByEmailIgnoreCase("faculty@example.com");
    }

    @Test
    void publicRegistrationAlwaysCreatesBcryptHashedStudent() {
        UserRepository repository = mock(UserRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        AuthService service = new AuthService(repository, encoder, mock(JwtService.class));
        when(repository.existsByEmailIgnoreCase("student@example.com")).thenReturn(false);
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Student User");
        request.setEmail("Student@example.com");
        request.setPassword("secure-password");

        service.register(request);

        var userCaptor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(repository).save(userCaptor.capture());
        User created = userCaptor.getValue();
        assertEquals(Role.STUDENT, created.getRole());
        assertNotEquals(request.getPassword(), created.getPassword());
        assertTrue(encoder.matches(request.getPassword(), created.getPassword()));
    }
}

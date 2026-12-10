package com.csitos.config;

import com.csitos.auth.service.JwtService;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Import(SecurityConfigIntegrationTest.TestOnlyController.class)
class SecurityConfigIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterChainProxy springSecurityFilterChain;

    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private UserRepository userRepository;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain)
                .build();
    }

    @Test
    void registrationAndLoginArePublicWithoutToken() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void protectedEndpointRejectsRequestWithoutToken() throws Exception {
        mockMvc.perform(get("/phase4-test/protected"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void protectedEndpointAcceptsValidToken() throws Exception {
        User user = new User("Test User", "test@example.com", "hashed-password", Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase("test@example.com")).thenReturn(Optional.of(user));
        String token = jwtService.generateToken(user);

        mockMvc.perform(get("/phase4-test/protected")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void protectedEndpointRejectsInvalidToken() throws Exception {
        mockMvc.perform(get("/phase4-test/protected")
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void notificationInboxIsScopedToAllAuthenticatedRolesAndAdminDashboardIsAdminOnly() throws Exception {
        for (Role role : Role.values()) {
            String email = role.name().toLowerCase() + "@example.com";
            User user = new User("Test User", email, "hashed-password", role);
            when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));
            String token = jwtService.generateToken(user);
            mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
            var adminSummary = mockMvc.perform(get("/api/timetable/admin/summary").header("Authorization", "Bearer " + token));
            if (role == Role.ADMIN) adminSummary.andExpect(status().isOk());
            else adminSummary.andExpect(status().isForbidden());
        }
    }

    @Test
    void corsAllowsConfiguredViteOrigin() throws Exception {
        mockMvc.perform(options("/phase4-test/protected")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void corsAllowsHeadMethod() throws Exception {
        mockMvc.perform(options("/phase4-test/protected")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "HEAD"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("HEAD")));
    }

    @RestController
    static class TestOnlyController {

        @GetMapping("/phase4-test/protected")
        String protectedEndpoint() {
            return "ok";
        }
    }
}

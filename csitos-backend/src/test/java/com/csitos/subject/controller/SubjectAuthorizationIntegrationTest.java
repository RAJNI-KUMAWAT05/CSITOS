package com.csitos.subject.controller;

import com.csitos.auth.service.JwtService;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import jakarta.servlet.Filter;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SubjectAuthorizationIntegrationTest {
    private static final String BODY = """
            {"subjectCode":"CS101","subjectName":"Programming","subjectType":"THEORY",
             "semester":1,"credits":3.0,"description":"Introductory"}
            """;

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private JwtService jwtService;
    @MockitoBean private SubjectRepository subjectRepository;
    @MockitoBean private UserRepository userRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain).build();
    }

    @Test
    void adminCanCreateUpdateAndDeleteSubjects() throws Exception {
        User admin = user(Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(subjectRepository.existsBySubjectCode("CS101")).thenReturn(false);
        when(subjectRepository.findById(1L)).thenReturn(Optional.of(subject()));
        when(subjectRepository.existsBySubjectCodeAndIdNot("CS101", 1L)).thenReturn(false);
        when(subjectRepository.saveAndFlush(any(Subject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/subjects").header("Authorization", bearer(admin))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.subjectCode").value("CS101"));
        mockMvc.perform(put("/api/subjects/1").header("Authorization", bearer(admin))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/subjects/1").header("Authorization", bearer(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    void adminCanDeactivateAndReactivateSubject() throws Exception {
        User admin = user(Role.ADMIN);
        Subject subject = subject();
        ReflectionTestUtils.setField(subject, "id", 1L);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(subjectRepository.findById(1L)).thenReturn(Optional.of(subject));
        when(subjectRepository.saveAndFlush(any(Subject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(patch("/api/subjects/1/status").header("Authorization", bearer(admin))
                        .contentType("application/json").content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(patch("/api/subjects/1/status").header("Authorization", bearer(admin))
                        .contentType("application/json").content("{\"active\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void statusUpdateRejectsMissingOrInvalidBodyAndUnknownSubject() throws Exception {
        mockMvc.perform(patch("/api/subjects/1/status").contentType("application/json")
                        .content("{\"active\":false}"))
                .andExpect(status().isUnauthorized());
        User admin = user(Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        mockMvc.perform(patch("/api/subjects/1/status").header("Authorization", bearer(admin))
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/subjects/1/status").header("Authorization", bearer(admin)))
                .andExpect(status().isBadRequest());
        when(subjectRepository.findById(999L)).thenReturn(Optional.empty());
        mockMvc.perform(patch("/api/subjects/999/status").header("Authorization", bearer(admin))
                        .contentType("application/json").content("{\"active\":false}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void facultyAndStudentCanReadButCannotWrite() throws Exception {
        for (Role role : List.of(Role.FACULTY, Role.STUDENT)) {
            User user = user(role);
            when(userRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
            when(subjectRepository.findAll()).thenReturn(List.of());
            mockMvc.perform(get("/api/subjects").header("Authorization", bearer(user)))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/subjects/semester/1/active")
                            .header("Authorization", bearer(user)))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/subjects").header("Authorization", bearer(user))
                            .contentType("application/json").content(BODY))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/subjects/1").header("Authorization", bearer(user))
                            .contentType("application/json").content(BODY))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/subjects/1").header("Authorization", bearer(user)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/subjects/1/status").header("Authorization", bearer(user))
                            .contentType("application/json").content("{\"active\":false}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void subjectEndpointsRequireAuthenticationAndRejectInvalidData() throws Exception {
        mockMvc.perform(get("/api/subjects")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/subjects").contentType("application/json").content(BODY))
                .andExpect(status().isUnauthorized());
        User admin = user(Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        mockMvc.perform(post("/api/subjects").header("Authorization", bearer(admin))
                        .contentType("application/json")
                        .content("{\"subjectCode\":\" \",\"semester\":9,\"credits\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/subjects/semester/9")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void headIsReadOnlyAndUnsupportedMethodsAreDenied() throws Exception {
        User student = user(Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase(student.getEmail())).thenReturn(Optional.of(student));
        mockMvc.perform(head("/api/subjects").header("Authorization", bearer(student)))
                .andExpect(status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                        "/api/subjects/1").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
    }

    private String bearer(User user) { return "Bearer " + jwtService.generateToken(user); }

    private User user(Role role) {
        String email = role.name().toLowerCase() + "@example.com";
        User user = new User(role.name(), email, "hashed-password", role);
        ReflectionTestUtils.setField(user, "id", role.ordinal() + 1L);
        return user;
    }

    private Subject subject() {
        Subject subject = new Subject();
        subject.setSubjectCode("CS101");
        subject.setSubjectName("Programming");
        subject.setSubjectType(SubjectType.THEORY);
        subject.setSemester(1);
        subject.setCredits(new BigDecimal("3.0"));
        return subject;
    }
}

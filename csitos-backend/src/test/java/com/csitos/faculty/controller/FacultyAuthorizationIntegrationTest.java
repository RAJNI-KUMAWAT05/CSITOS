package com.csitos.faculty.controller;

import com.csitos.auth.service.JwtService;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import jakarta.servlet.Filter;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class FacultyAuthorizationIntegrationTest {
    private static final String REQUEST_BODY = """
            {
              "employeeId": "FAC-001",
              "designation": "Assistant Professor",
              "specialization": "Networks",
              "phoneNumber": "1234567890",
              "joiningDate": "2020-06-01",
              "userId": 22
            }
            """;
    private static final String UPDATE_BODY = """
            {
              "employeeId": "FAC-001",
              "designation": "Associate Professor",
              "specialization": "Networks",
              "phoneNumber": "1234567890",
              "joiningDate": "2020-06-01"
            }
            """;

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private JwtService jwtService;

    @MockitoBean private FacultyRepository facultyRepository;
    @MockitoBean private UserRepository userRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain)
                .build();
    }

    @Test
    void adminCanCreateReadUpdateAndDeleteFaculty() throws Exception {
        User admin = user(1L, Role.ADMIN);
        User facultyUser = user(22L, Role.FACULTY);
        Faculty faculty = faculty(7L, facultyUser);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.findById(22L)).thenReturn(Optional.of(facultyUser));
        when(facultyRepository.existsByEmployeeIdIgnoreCase("FAC-001")).thenReturn(false);
        when(facultyRepository.existsByUser_Id(22L)).thenReturn(false);
        when(facultyRepository.findAllByOrderByEmployeeIdAsc()).thenReturn(List.of(faculty));
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(facultyRepository.existsByEmployeeIdIgnoreCaseAndIdNot("FAC-001", 7L)).thenReturn(false);
        when(facultyRepository.saveAndFlush(any(Faculty.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/faculty")
                        .header("Authorization", bearer(admin))
                        .contentType("application/json").content(REQUEST_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("faculty@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist());
        mockMvc.perform(get("/api/faculty")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].employeeId").value("FAC-001"));
        mockMvc.perform(get("/api/faculty/7")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/faculty/7")
                        .header("Authorization", bearer(admin))
                        .contentType("application/json").content(UPDATE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("faculty@example.com"));
        mockMvc.perform(delete("/api/faculty/7")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    void invalidCreateAndUpdateRequestsReturn400() throws Exception {
        User admin = user(1L, Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));

        mockMvc.perform(post("/api/faculty")
                        .header("Authorization", bearer(admin))
                        .contentType("application/json")
                        .content("{\"employeeId\":\" \",\"designation\":\" \",\"userId\":null}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/faculty/7")
                        .header("Authorization", bearer(admin))
                        .contentType("application/json")
                        .content("{\"employeeId\":\"FAC-001\",\"designation\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void facultyCanReadOnlyTheirOwnProfileAndCannotModifyProfiles() throws Exception {
        User facultyUser = user(22L, Role.FACULTY);
        Faculty ownFaculty = faculty(7L, facultyUser);
        User otherUser = new User("Other Faculty", "other-faculty@example.com", "hash", Role.FACULTY);
        ReflectionTestUtils.setField(otherUser, "id", 23L);
        when(userRepository.findByEmailIgnoreCase("faculty@example.com")).thenReturn(Optional.of(facultyUser));
        when(facultyRepository.findByUser_EmailIgnoreCase("faculty@example.com"))
                .thenReturn(Optional.of(ownFaculty));
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(ownFaculty));
        when(facultyRepository.findById(8L)).thenReturn(Optional.of(faculty(8L, otherUser)));

        mockMvc.perform(get("/api/faculty").header("Authorization", bearer(facultyUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty/me").header("Authorization", bearer(facultyUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty/7").header("Authorization", bearer(facultyUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty/8").header("Authorization", bearer(facultyUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/faculty").header("Authorization", bearer(facultyUser))
                        .contentType("application/json").content(REQUEST_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/faculty/7").header("Authorization", bearer(facultyUser))
                        .contentType("application/json").content(REQUEST_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/faculty/7").header("Authorization", bearer(facultyUser)))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCannotReadOrModifyFacultyProfiles() throws Exception {
        User student = user(3L, Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));

        mockMvc.perform(get("/api/faculty").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty/7").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/faculty").header("Authorization", bearer(student))
                        .contentType("application/json").content(REQUEST_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/faculty/7").header("Authorization", bearer(student))
                        .contentType("application/json").content(REQUEST_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/faculty/7").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user);
    }

    private User user(Long id, Role role) {
        String email = switch (role) {
            case ADMIN -> "admin@example.com";
            case FACULTY -> "faculty@example.com";
            case STUDENT -> "student@example.com";
        };
        User user = new User(role.name(), email, "hashed-password", role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Faculty faculty(Long id, User user) {
        Faculty faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", id);
        faculty.setEmployeeId("FAC-001");
        faculty.setDesignation("Assistant Professor");
        faculty.setSpecialization("Networks");
        faculty.setPhoneNumber("1234567890");
        faculty.setJoiningDate(LocalDate.of(2020, 6, 1));
        faculty.setUser(user);
        return faculty;
    }
}

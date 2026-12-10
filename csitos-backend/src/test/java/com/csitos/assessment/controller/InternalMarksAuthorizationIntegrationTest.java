package com.csitos.assessment.controller;

import com.csitos.assessment.dto.StudentInternalMarksResponse;
import com.csitos.assessment.service.AssessmentReportService;
import com.csitos.assessment.service.AssessmentService;
import com.csitos.assessment.service.StudentMarksService;
import com.csitos.auth.service.JwtService;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import jakarta.servlet.Filter;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class InternalMarksAuthorizationIntegrationTest {
    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private JwtService jwtService;
    @MockitoBean private AssessmentService assessmentService;
    @MockitoBean private StudentMarksService marksService;
    @MockitoBean private AssessmentReportService reportService;
    @MockitoBean private UserRepository userRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain).build();
    }

    @Test
    void studentsCanReadOnlyTheirMarksAndCannotUseFacultyEndpoints() throws Exception {
        User student = user(Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase(student.getEmail())).thenReturn(Optional.of(student));
        when(marksService.getMyPublishedMarks(student.getEmail()))
                .thenReturn(new StudentInternalMarksResponse(false, List.of()));

        mockMvc.perform(get("/api/student/internal-marks").header("Authorization", bearer(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.hasPublishedMarks").value(false))
                .andExpect(jsonPath("$.marks").isEmpty());
        mockMvc.perform(get("/api/assessments/1/marks").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/assessments/1/marks").header("Authorization", bearer(student))
                        .contentType("application/json")
                        .content("{\"marks\":[{\"studentId\":1,\"obtainedMarks\":10}]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/assessments/1/publication").header("Authorization", bearer(student))
                        .contentType("application/json").content("{\"published\":true}"))
                .andExpect(status().isForbidden());
        verify(marksService).getMyPublishedMarks(student.getEmail());
    }

    @Test
    void facultyCanReachMarksEndpoints() throws Exception {
        User faculty = user(Role.FACULTY);
        when(userRepository.findByEmailIgnoreCase(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(marksService.getFacultyMarks(1L, faculty.getEmail())).thenReturn(null);
        when(marksService.saveMarks(any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/assessments/1/marks").header("Authorization", bearer(faculty)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/assessments/1/marks").header("Authorization", bearer(faculty))
                        .contentType("application/json")
                        .content("{\"marks\":[{\"studentId\":1,\"obtainedMarks\":10}]}"))
                .andExpect(status().isOk());
    }

    private String bearer(User user) { return "Bearer " + jwtService.generateToken(user); }

    private User user(Role role) {
        String email = role.name().toLowerCase() + "@example.com";
        User user = new User(role.name(), email, "hashed-password", role);
        ReflectionTestUtils.setField(user, "id", (long) email.hashCode());
        return user;
    }
}

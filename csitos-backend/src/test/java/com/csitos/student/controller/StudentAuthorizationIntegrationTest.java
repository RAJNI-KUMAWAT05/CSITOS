package com.csitos.student.controller;

import com.csitos.auth.service.JwtService;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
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

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
class StudentAuthorizationIntegrationTest {

    private static final String BASE_REQUEST = """
            {
              "enrollmentNumber": "ENR-001",
              "semester": 4,
              "academicYear": "2025-2026",
              "phoneNumber": "+1 555 0100",
              "userId": 7
            }
            """;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterChainProxy springSecurityFilterChain;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private StudentRepository studentRepository;

    @MockitoBean
    private UserRepository userRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain)
                .build();
    }

    @Test
    void adminCanCreateStudent() throws Exception {
        User linkedStudent = user(7L, Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user(1L, Role.ADMIN)));
        when(userRepository.findById(7L)).thenReturn(Optional.of(linkedStudent));
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("ENR-001")).thenReturn(false);
        when(studentRepository.findByUser_Id(7L)).thenReturn(Optional.empty());
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/students")
                        .header("Authorization", bearer(user(1L, Role.ADMIN)))
                        .contentType("application/json")
                        .content(BASE_REQUEST))
                .andExpect(status().isCreated());
    }

    @Test
    void onlyAdminCanUseDepartmentStudentManagementEndpoints() throws Exception {
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user(1L, Role.ADMIN)));
        when(userRepository.findByEmailIgnoreCase("faculty@example.com")).thenReturn(Optional.of(user(2L, Role.FACULTY)));
        when(studentRepository.findAllByOrderByEnrollmentNumberAsc()).thenReturn(List.of());

        mockMvc.perform(get("/api/students")
                        .header("Authorization", bearer(user(1L, Role.ADMIN))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/students")
                        .header("Authorization", bearer(user(2L, Role.FACULTY))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/students/12")
                        .header("Authorization", bearer(user(2L, Role.FACULTY))))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCannotAccessAdministrativeOperations() throws Exception {
        when(userRepository.findByEmailIgnoreCase("student@example.com"))
                .thenReturn(Optional.of(user(3L, Role.STUDENT)));

        mockMvc.perform(get("/api/students")
                        .header("Authorization", bearer(user(3L, Role.STUDENT))))
                .andExpect(status().isForbidden());
        mockMvc.perform(head("/api/students")
                        .header("Authorization", bearer(user(3L, Role.STUDENT))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/students")
                        .header("Authorization", bearer(user(3L, Role.STUDENT)))
                        .contentType("application/json")
                        .content(BASE_REQUEST))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCanOnlyResolveTheirOwnProfile() throws Exception {
        User requester = user(3L, Role.STUDENT);
        Student ownProfile = student(31L, requester);
        when(userRepository.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(requester));
        when(studentRepository.findByUser_Email("student@example.com")).thenReturn(Optional.of(ownProfile));

        mockMvc.perform(get("/api/students/me")
                        .header("Authorization", bearer(requester)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(31))
                .andExpect(jsonPath("$.enrollmentNumber").value("ENR-001"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.userId").doesNotExist());
        verify(studentRepository).findByUser_Email("student@example.com");
    }

    @Test
    void studentWithoutLinkedProfileGetsNotFound() throws Exception {
        User requester = user(3L, Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(requester));
        when(studentRepository.findByUser_Email("student@example.com")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/students/me")
                        .header("Authorization", bearer(requester)))
                .andExpect(status().isNotFound());
    }

    @Test
    void nonStudentCannotUseCurrentStudentProfileEndpoint() throws Exception {
        User admin = user(1L, Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));

        mockMvc.perform(get("/api/students/me")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isForbidden());
    }

    @Test
    void currentStudentProfileRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/students/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accountProvisioningIsAdminOnly() throws Exception {
        User admin = user(1L, Role.ADMIN);
        User student = user(3L, Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));
        when(userRepository.findByRoleOrderByFullNameAsc(Role.STUDENT)).thenReturn(List.of());

        mockMvc.perform(get("/api/admin/provisioning/student-users")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/provisioning/student-users")
                        .header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/provisioning/student-users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void facultyCannotCreateOrChangeStudents() throws Exception {
        when(userRepository.findByEmailIgnoreCase("faculty@example.com"))
                .thenReturn(Optional.of(user(2L, Role.FACULTY)));

        mockMvc.perform(post("/api/students")
                        .header("Authorization", bearer(user(2L, Role.FACULTY)))
                        .contentType("application/json")
                        .content(BASE_REQUEST))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/students/12")
                        .header("Authorization", bearer(user(2L, Role.FACULTY))))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateEnrollmentReturnsConflict() throws Exception {
        when(userRepository.findByEmailIgnoreCase("admin@example.com"))
                .thenReturn(Optional.of(user(1L, Role.ADMIN)));
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("ENR-001")).thenReturn(true);

        mockMvc.perform(post("/api/students")
                        .header("Authorization", bearer(user(1L, Role.ADMIN)))
                        .contentType("application/json")
                        .content(BASE_REQUEST))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidUserAssociationReturnsBadRequest() throws Exception {
        when(userRepository.findByEmailIgnoreCase("admin@example.com"))
                .thenReturn(Optional.of(user(1L, Role.ADMIN)));
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("ENR-001")).thenReturn(false);
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/students")
                        .header("Authorization", bearer(user(1L, Role.ADMIN)))
                        .contentType("application/json")
                        .content(BASE_REQUEST))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminCanFetchUpdateAndDeleteStudent() throws Exception {
        User linkedStudent = user(7L, Role.STUDENT);
        Student student = student(12L, linkedStudent);
        when(userRepository.findByEmailIgnoreCase("admin@example.com"))
                .thenReturn(Optional.of(user(1L, Role.ADMIN)));
        when(studentRepository.findAllByOrderByEnrollmentNumberAsc()).thenReturn(List.of(student));
        when(studentRepository.findById(12L)).thenReturn(Optional.of(student));
        when(studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot("ENR-001", 12L)).thenReturn(false);
        when(userRepository.findById(7L)).thenReturn(Optional.of(linkedStudent));
        when(studentRepository.findByUser_Id(7L)).thenReturn(Optional.of(student));
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(get("/api/students/12")
                        .header("Authorization", bearer(user(1L, Role.ADMIN))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/students/12")
                        .header("Authorization", bearer(user(1L, Role.ADMIN)))
                        .contentType("application/json")
                        .content(BASE_REQUEST))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/students/12")
                        .header("Authorization", bearer(user(1L, Role.ADMIN))))
                .andExpect(status().isNoContent());
        verify(studentRepository).delete(student);
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user);
    }

    private User user(Long id, Role role) {
        String email = switch (role) {
            case ADMIN -> "admin@example.com";
            case FACULTY -> "faculty@example.com";
            case STUDENT -> id == 7L ? "linked-student@example.com" : "student@example.com";
        };
        User user = new User(role.name(), email, "hash", role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Student student(Long id, User user) {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", id);
        student.setEnrollmentNumber("ENR-001");
        student.setSemester(4);
        student.setAcademicYear("2025-2026");
        student.setUser(user);
        return student;
    }

}

package com.csitos.studentSemester.controller;

import com.csitos.auth.service.JwtService;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import jakarta.servlet.Filter;
import java.time.LocalDate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class StudentSemesterAuthorizationIntegrationTest {
    private static final String BODY = """
            {"studentId":6,"academicYear":"2026-2027","semester":1,"enrollmentDate":"2026-08-01"}
            """;

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private JwtService jwtService;
    @MockitoBean private StudentSemesterRepository assignmentRepository;
    @MockitoBean private StudentRepository studentRepository;
    @MockitoBean private UserRepository userRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain).build();
    }

    @Test
    void adminCanCreateReadChangeStatusPromoteAndDelete() throws Exception {
        User admin = user(Role.ADMIN);
        Student student = student(6L, user(Role.STUDENT));
        StudentSemester current = assignment(1L, student, 1, StudentSemesterStatus.CURRENT);
        when(userRepository.findByEmailIgnoreCase(admin.getEmail())).thenReturn(Optional.of(admin));
        when(studentRepository.findById(6L)).thenReturn(Optional.of(student));
        when(studentRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(student));
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 1))
                .thenReturn(false);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.empty(), Optional.of(current));
        when(assignmentRepository.saveAndFlush(any(StudentSemester.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(assignmentRepository.findAll()).thenReturn(List.of(current));
        when(assignmentRepository.findById(1L)).thenReturn(Optional.of(current));
        when(assignmentRepository.findByStudent_IdOrderByAcademicYearDescSemesterAsc(6L))
                .thenReturn(List.of(current));
        when(assignmentRepository.findByAcademicYearOrderBySemesterAsc("2026-2027"))
                .thenReturn(List.of(current));
        when(assignmentRepository.findBySemesterOrderByAcademicYearDesc(1)).thenReturn(List.of(current));
        when(assignmentRepository.findStudentIdByAssignmentId(1L)).thenReturn(Optional.of(6L));

        mockMvc.perform(post("/api/student-semesters").header("Authorization", bearer(admin))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CURRENT"));
        mockMvc.perform(get("/api/student-semesters").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/1").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/student/6").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/academic-year/2026-2027")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/semester/1").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/student/6/current")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/student-semesters/1/status").header("Authorization", bearer(admin))
                        .contentType("application/json").content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        current.setStatus(StudentSemesterStatus.CURRENT);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(current));
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 2))
                .thenReturn(false);
        mockMvc.perform(post("/api/student-semesters/student/6/promote")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.semester").value(2));
        mockMvc.perform(delete("/api/student-semesters/1").header("Authorization", bearer(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    void studentCanReadOnlyOwnHistoryAndCurrentAssignment() throws Exception {
        User ownUser = user(Role.STUDENT);
        Student ownStudent = student(6L, ownUser);
        Student otherStudent = student(8L, userWithEmail("other@student.example.com", Role.STUDENT));
        StudentSemester own = assignment(1L, ownStudent, 1, StudentSemesterStatus.CURRENT);
        when(userRepository.findByEmailIgnoreCase(ownUser.getEmail())).thenReturn(Optional.of(ownUser));
        when(studentRepository.findById(6L)).thenReturn(Optional.of(ownStudent));
        when(studentRepository.findById(8L)).thenReturn(Optional.of(otherStudent));
        when(studentRepository.findByUser_Email(ownUser.getEmail())).thenReturn(Optional.of(ownStudent));
        when(assignmentRepository.findById(1L)).thenReturn(Optional.of(own));
        when(assignmentRepository.findByStudent_IdOrderByAcademicYearDescSemesterAsc(6L))
                .thenReturn(List.of(own));
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(own));
        when(assignmentRepository.findByStudent_IdAndAcademicYearOrderBySemesterAsc(6L, "2026-2027"))
                .thenReturn(List.of(own));
        when(assignmentRepository.findByStudent_IdOrderByAcademicYearDescSemesterAsc(6L))
                .thenReturn(List.of(own));

        mockMvc.perform(get("/api/student-semesters/1").header("Authorization", bearer(ownUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/student/6").header("Authorization", bearer(ownUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/student/6/current")
                        .header("Authorization", bearer(ownUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/academic-year/2026-2027")
                        .header("Authorization", bearer(ownUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/semester/1")
                        .header("Authorization", bearer(ownUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student-semesters/student/8").header("Authorization", bearer(ownUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/student-semesters").header("Authorization", bearer(ownUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/student-semesters").header("Authorization", bearer(ownUser))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/student-semesters/1/status").header("Authorization", bearer(ownUser))
                        .contentType("application/json").content("{\"status\":\"WITHDRAWN\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/student-semesters/student/6/promote")
                        .header("Authorization", bearer(ownUser)))
                .andExpect(status().isForbidden());
    }

    @Test
    void facultyAndUnauthenticatedUsersCannotAccessModule() throws Exception {
        mockMvc.perform(get("/api/student-semesters")).andExpect(status().isUnauthorized());
        User faculty = user(Role.FACULTY);
        when(userRepository.findByEmailIgnoreCase(faculty.getEmail())).thenReturn(Optional.of(faculty));
        mockMvc.perform(get("/api/student-semesters").header("Authorization", bearer(faculty)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/student-semesters/student/6").header("Authorization", bearer(faculty)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/student-semesters").header("Authorization", bearer(faculty))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidRequestAndStatusBodiesReturn400() throws Exception {
        User admin = user(Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase(admin.getEmail())).thenReturn(Optional.of(admin));
        mockMvc.perform(post("/api/student-semesters").header("Authorization", bearer(admin))
                        .contentType("application/json")
                        .content("{\"studentId\":-1,\"academicYear\":\"2026-2028\",\"semester\":9}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/student-semesters/1/status").header("Authorization", bearer(admin))
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    private String bearer(User user) { return "Bearer " + jwtService.generateToken(user); }

    private User user(Role role) {
        return userWithEmail(role.name().toLowerCase() + "@example.com", role);
    }

    private User userWithEmail(String email, Role role) {
        User user = new User(role.name(), email, "hash", role);
        ReflectionTestUtils.setField(user, "id", (long) email.hashCode());
        return user;
    }

    private Student student(Long id, User user) {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", id);
        student.setEnrollmentNumber("ENR-" + id);
        student.setUser(user);
        return student;
    }

    private StudentSemester assignment(Long id, Student student, int semester, StudentSemesterStatus status) {
        StudentSemester assignment = new StudentSemester();
        ReflectionTestUtils.setField(assignment, "id", id);
        assignment.setStudent(student);
        assignment.setAcademicYear("2026-2027");
        assignment.setSemester(semester);
        assignment.setEnrollmentDate(LocalDate.of(2026, 8, 1));
        assignment.setStatus(status);
        return assignment;
    }
}

package com.csitos.facultySubject.controller;

import com.csitos.auth.service.JwtService;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class FacultySubjectAuthorizationIntegrationTest {
    private static final String BODY = """
            {"facultyId":7,"subjectId":3,"academicYear":"2026-2027","semester":1}
            """;

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private JwtService jwtService;
    @MockitoBean private FacultySubjectRepository assignmentRepository;
    @MockitoBean private FacultyRepository facultyRepository;
    @MockitoBean private SubjectRepository subjectRepository;
    @MockitoBean private UserRepository userRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain).build();
    }

    @Test
    void adminCanCreateReadAndDeleteAssignments() throws Exception {
        User admin = user(Role.ADMIN);
        Faculty faculty = faculty(7L, user(Role.FACULTY));
        Subject subject = subject(3L);
        FacultySubject assignment = assignment(5L, faculty, subject);
        when(userRepository.findByEmailIgnoreCase(admin.getEmail())).thenReturn(Optional.of(admin));
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(assignmentRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                7L, 3L, "2026-2027", 1)).thenReturn(false);
        when(assignmentRepository.saveAndFlush(any(FacultySubject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(assignmentRepository.findAllByOrderByAcademicYearDescSemesterAsc()).thenReturn(List.of(assignment));
        when(assignmentRepository.findById(5L)).thenReturn(Optional.of(assignment));
        when(assignmentRepository.findByFaculty_IdOrderByAcademicYearDescSemesterAsc(7L))
                .thenReturn(List.of(assignment));
        when(assignmentRepository.findBySubject_IdOrderByAcademicYearDescSemesterAsc(3L))
                .thenReturn(List.of(assignment));
        when(assignmentRepository.findByAcademicYearOrderBySemesterAsc("2026-2027"))
                .thenReturn(List.of(assignment));

        mockMvc.perform(post("/api/faculty-subjects").header("Authorization", bearer(admin))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.facultyId").value(7));
        mockMvc.perform(get("/api/faculty-subjects").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].subjectCode").value("CS101"));
        mockMvc.perform(get("/api/faculty-subjects/5").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty-subjects/faculty/7").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty-subjects/subject/3").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty-subjects/academic-year/2026-2027")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/faculty-subjects/5").header("Authorization", bearer(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    void facultyCanReadOwnAssignmentsButNotOtherProfilesOrAllAssignments() throws Exception {
        User currentUser = user(Role.FACULTY);
        Faculty ownFaculty = faculty(7L, currentUser);
        Faculty otherFaculty = faculty(8L, userWithEmail("other@example.com", Role.FACULTY));
        Subject subject = subject(3L);
        FacultySubject ownAssignment = assignment(5L, ownFaculty, subject);
        FacultySubject otherAssignment = assignment(6L, otherFaculty, subject);
        when(userRepository.findByEmailIgnoreCase(currentUser.getEmail())).thenReturn(Optional.of(currentUser));
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(ownFaculty));
        when(facultyRepository.findById(8L)).thenReturn(Optional.of(otherFaculty));
        when(assignmentRepository.findById(5L)).thenReturn(Optional.of(ownAssignment));
        when(assignmentRepository.findById(6L)).thenReturn(Optional.of(otherAssignment));
        when(assignmentRepository.findByFaculty_IdOrderByAcademicYearDescSemesterAsc(7L))
                .thenReturn(List.of(ownAssignment));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(assignmentRepository.findBySubject_IdOrderByAcademicYearDescSemesterAsc(3L))
                .thenReturn(List.of(ownAssignment, otherAssignment));
        when(facultyRepository.findByUser_Email(currentUser.getEmail())).thenReturn(Optional.of(ownFaculty));
        when(assignmentRepository.findByFaculty_IdAndAcademicYearOrderBySemesterAsc(7L, "2026-2027"))
                .thenReturn(List.of(ownAssignment));

        mockMvc.perform(get("/api/faculty-subjects/5").header("Authorization", bearer(currentUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty-subjects/6").header("Authorization", bearer(currentUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty-subjects/faculty/7").header("Authorization", bearer(currentUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty-subjects/subject/3").header("Authorization", bearer(currentUser)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].facultyId").value(7))
                .andExpect(jsonPath("$[1]").doesNotExist());
        mockMvc.perform(get("/api/faculty-subjects/academic-year/2026-2027")
                        .header("Authorization", bearer(currentUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty-subjects").header("Authorization", bearer(currentUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty-subjects/faculty/8").header("Authorization", bearer(currentUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty-subjects/academic-year/2026-2027")
                        .header("Authorization", bearer(currentUser)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/faculty-subjects").header("Authorization", bearer(currentUser))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/faculty-subjects/5").header("Authorization", bearer(currentUser)))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentAndUnauthenticatedUserCannotAccessAssignments() throws Exception {
        mockMvc.perform(get("/api/faculty-subjects")).andExpect(status().isUnauthorized());
        User student = user(Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase(student.getEmail())).thenReturn(Optional.of(student));
        mockMvc.perform(get("/api/faculty-subjects").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty-subjects/5").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/faculty-subjects").header("Authorization", bearer(student))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidAssignmentBodyReturns400() throws Exception {
        User admin = user(Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase(admin.getEmail())).thenReturn(Optional.of(admin));
        mockMvc.perform(post("/api/faculty-subjects").header("Authorization", bearer(admin))
                        .contentType("application/json")
                        .content("{\"facultyId\":-1,\"subjectId\":null,\"academicYear\":\"bad\",\"semester\":9}"))
                .andExpect(status().isBadRequest());
    }

    private String bearer(User user) { return "Bearer " + jwtService.generateToken(user); }

    private User user(Role role) {
        String email = role.name().toLowerCase() + "@example.com";
        return userWithEmail(email, role);
    }

    private User userWithEmail(String email, Role role) {
        User user = new User(role.name(), email, "hashed-password", role);
        ReflectionTestUtils.setField(user, "id", (long) email.hashCode());
        return user;
    }

    private Faculty faculty(Long id, User user) {
        Faculty faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", id);
        faculty.setEmployeeId("FAC-" + id);
        faculty.setDesignation("Lecturer");
        faculty.setUser(user);
        return faculty;
    }

    private Subject subject(Long id) {
        Subject subject = new Subject();
        ReflectionTestUtils.setField(subject, "id", id);
        subject.setSubjectCode("CS101");
        subject.setSubjectName("Programming");
        subject.setSubjectType(SubjectType.THEORY);
        subject.setSemester(1);
        subject.setCredits(new BigDecimal("3.00"));
        subject.setActive(true);
        return subject;
    }

    private FacultySubject assignment(Long id, Faculty faculty, Subject subject) {
        FacultySubject assignment = new FacultySubject();
        ReflectionTestUtils.setField(assignment, "id", id);
        assignment.setFaculty(faculty);
        assignment.setSubject(subject);
        assignment.setAcademicYear("2026-2027");
        assignment.setSemester(1);
        return assignment;
    }
}

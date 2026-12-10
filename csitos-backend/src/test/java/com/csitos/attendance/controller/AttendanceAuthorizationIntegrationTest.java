package com.csitos.attendance.controller;

import com.csitos.attendance.entity.AttendanceRecord;
import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceSessionStatus;
import com.csitos.attendance.entity.AttendanceStatus;
import com.csitos.attendance.repository.AttendanceRecordRepository;
import com.csitos.attendance.repository.AttendanceSessionRepository;
import com.csitos.auth.service.JwtService;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import jakarta.servlet.Filter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AttendanceAuthorizationIntegrationTest {
    private static final String SESSION_BODY = """
            {"facultySubjectId":30,"sessionDate":"%s","sessionNumber":1,
             "startTime":"09:00:00","endTime":"10:00:00"}
            """.formatted(LocalDate.now().plusDays(1));
    private static final String RECORD_BODY = """
            {"studentSemesterId":31,"status":"PRESENT","remarks":""}
            """;

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private JwtService jwtService;
    @MockitoBean private AttendanceSessionRepository sessionRepository;
    @MockitoBean private AttendanceRecordRepository recordRepository;
    @MockitoBean private FacultySubjectRepository facultySubjectRepository;
    @MockitoBean private FacultyRepository facultyRepository;
    @MockitoBean private StudentSemesterRepository studentSemesterRepository;
    @MockitoBean private StudentRepository studentRepository;
    @MockitoBean private SubjectRepository subjectRepository;
    @MockitoBean private UserRepository userRepository;
    private MockMvc mockMvc;
    private Faculty faculty;
    private FacultySubject facultySubject;
    private Subject subject;
    private Student student;
    private StudentSemester studentSemester;
    private AttendanceSession session;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain).build();
        faculty = faculty(7L, user(Role.FACULTY));
        subject = subject(11L);
        facultySubject = new FacultySubject();
        ReflectionTestUtils.setField(facultySubject, "id", 30L);
        facultySubject.setFaculty(faculty);
        facultySubject.setSubject(subject);
        facultySubject.setAcademicYear("2026-2027");
        facultySubject.setSemester(2);
        student = student(3L, user(Role.STUDENT));
        studentSemester = new StudentSemester();
        ReflectionTestUtils.setField(studentSemester, "id", 31L);
        studentSemester.setStudent(student);
        studentSemester.setAcademicYear("2026-2027");
        studentSemester.setSemester(2);
        studentSemester.setEnrollmentDate(LocalDate.of(2026, 8, 1));
        studentSemester.setStatus(StudentSemesterStatus.CURRENT);
        session = session(70L, facultySubject);
    }

    @Test
    void adminCanCreateSessionMarkAttendanceAndCloseSession() throws Exception {
        User admin = user(Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase(admin.getEmail())).thenReturn(Optional.of(admin));
        when(facultySubjectRepository.findById(30L)).thenReturn(Optional.of(facultySubject));
        when(sessionRepository.existsByFacultySubject_IdAndSessionDateAndSessionNumber(
                30L, LocalDate.now().plusDays(1), 1)).thenReturn(false);
        when(sessionRepository.saveAndFlush(any(AttendanceSession.class))).thenAnswer(invocation -> {
            AttendanceSession created = invocation.getArgument(0);
            ReflectionTestUtils.setField(created, "id", 70L);
            return created;
        });
        when(recordRepository.countStatusesBySessionIds(List.of(70L),
                AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, AttendanceStatus.LATE)).thenReturn(List.of());
        when(studentSemesterRepository.countCurrentStudentsByAcademicPeriod(StudentSemesterStatus.CURRENT))
                .thenReturn(List.of());
        when(sessionRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(session));
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        when(recordRepository.existsByAttendanceSession_IdAndStudentSemester_Id(70L, 31L)).thenReturn(false);
        when(recordRepository.saveAndFlush(any(AttendanceRecord.class))).thenAnswer(invocation -> {
            AttendanceRecord record = invocation.getArgument(0);
            ReflectionTestUtils.setField(record, "id", 90L);
            return record;
        });

        mockMvc.perform(post("/api/attendance/sessions").header("Authorization", bearer(admin))
                        .contentType("application/json").content(SESSION_BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"));
        mockMvc.perform(post("/api/attendance/sessions/70/records").header("Authorization", bearer(admin))
                        .contentType("application/json").content(RECORD_BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.studentId").value(3));
        mockMvc.perform(patch("/api/attendance/sessions/70/status").header("Authorization", bearer(admin))
                        .contentType("application/json").content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    void facultyCanAccessOwnSessionsButNotOtherFacultySessions() throws Exception {
        User facultyUser = user(Role.FACULTY);
        when(userRepository.findByEmailIgnoreCase(facultyUser.getEmail())).thenReturn(Optional.of(facultyUser));
        when(sessionRepository.findById(70L)).thenReturn(Optional.of(session));
        mockMvc.perform(get("/api/attendance/sessions/70").header("Authorization", bearer(facultyUser)))
                .andExpect(status().isOk());

        Faculty otherFaculty = faculty(8L, userWithEmail("other@example.com", Role.FACULTY));
        FacultySubject otherAssignment = new FacultySubject();
        otherAssignment.setFaculty(otherFaculty);
        otherAssignment.setSubject(subject);
        otherAssignment.setAcademicYear("2026-2027");
        otherAssignment.setSemester(2);
        AttendanceSession otherSession = session(71L, otherAssignment);
        when(sessionRepository.findById(71L)).thenReturn(Optional.of(otherSession));
        mockMvc.perform(get("/api/attendance/sessions/71").header("Authorization", bearer(facultyUser)))
                .andExpect(status().isForbidden());
        when(facultySubjectRepository.findById(30L)).thenReturn(Optional.of(otherAssignment));
        mockMvc.perform(post("/api/attendance/sessions").header("Authorization", bearer(facultyUser))
                        .contentType("application/json").content(SESSION_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCanReadOwnAttendanceOnlyAndCannotMarkAttendance() throws Exception {
        User studentUser = user(Role.STUDENT);
        when(userRepository.findByEmailIgnoreCase(studentUser.getEmail())).thenReturn(Optional.of(studentUser));
        when(studentRepository.findById(3L)).thenReturn(Optional.of(student));
        when(recordRepository.findByStudentSemester_Student_IdOrderByAttendanceSession_SessionDateDesc(3L))
                .thenReturn(List.of());
        mockMvc.perform(get("/api/attendance/students/3/records").header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/attendance/students/3/summary").header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attendancePercentage").value(0.0));
        Student otherStudent = student(4L, userWithEmail("other@student.example.com", Role.STUDENT));
        when(studentRepository.findById(4L)).thenReturn(Optional.of(otherStudent));
        mockMvc.perform(get("/api/attendance/students/4/records").header("Authorization", bearer(studentUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/attendance/sessions/70/records").header("Authorization", bearer(studentUser))
                        .contentType("application/json").content(RECORD_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void facultyCannotMarkAttendanceAfterSessionIsClosedAndAnonymousCannotAccess() throws Exception {
        mockMvc.perform(get("/api/attendance/sessions")).andExpect(status().isUnauthorized());
        User facultyUser = user(Role.FACULTY);
        when(userRepository.findByEmailIgnoreCase(facultyUser.getEmail())).thenReturn(Optional.of(facultyUser));
        session.setStatus(AttendanceSessionStatus.CLOSED);
        when(sessionRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(session));
        mockMvc.perform(post("/api/attendance/sessions/70/records").header("Authorization", bearer(facultyUser))
                        .contentType("application/json").content(RECORD_BODY))
                .andExpect(status().isConflict());
    }

    private String bearer(User user) { return "Bearer " + jwtService.generateToken(user); }

    private User user(Role role) { return userWithEmail(role.name().toLowerCase() + "@example.com", role); }

    private User userWithEmail(String email, Role role) {
        User user = new User(role.name(), email, "hash", role);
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
        subject.setSemester(2);
        subject.setCredits(new BigDecimal("3.00"));
        subject.setActive(true);
        return subject;
    }

    private Student student(Long id, User user) {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", id);
        student.setEnrollmentNumber("ENR-" + id);
        student.setUser(user);
        return student;
    }

    private AttendanceSession session(Long id, FacultySubject assignment) {
        AttendanceSession session = new AttendanceSession();
        ReflectionTestUtils.setField(session, "id", id);
        session.setFacultySubject(assignment);
        session.setSessionDate(LocalDate.now());
        session.setSessionNumber(1);
        session.setStartTime(LocalTime.MIN);
        session.setExpiresAt(java.time.LocalDateTime.now().plusHours(2));
        session.setStatus(AttendanceSessionStatus.OPEN);
        return session;
    }
}

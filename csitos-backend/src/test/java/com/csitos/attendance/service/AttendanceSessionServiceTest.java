package com.csitos.attendance.service;

import com.csitos.attendance.dto.AttendanceSessionRequest;
import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceSessionStatus;
import com.csitos.attendance.entity.AttendanceStatus;
import com.csitos.attendance.repository.AttendanceRecordRepository;
import com.csitos.attendance.repository.AttendanceSessionRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.repository.ClassSectionRepository;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttendanceSessionServiceTest {
    private static final String UNIQUE_CONSTRAINT = "uk_attendance_session_assignment_date_number";
    @Mock private AttendanceSessionRepository sessionRepository;
    @Mock private AttendanceRecordRepository recordRepository;
    @Mock private FacultySubjectRepository facultySubjectRepository;
    @Mock private FacultyRepository facultyRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private StudentSemesterRepository studentSemesterRepository;
    @Mock private ClassSectionRepository classSectionRepository;
    @InjectMocks private AttendanceSessionService service;

    private Faculty faculty;
    private Subject subject;
    private FacultySubject facultySubject;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "classSectionRepository", classSectionRepository);
        User user = new User("Faculty One", "faculty@example.com", "hash", Role.FACULTY);
        ReflectionTestUtils.setField(user, "id", 8L);
        faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", 4L);
        faculty.setEmployeeId("FAC-004");
        faculty.setDesignation("Lecturer");
        faculty.setUser(user);
        subject = new Subject();
        ReflectionTestUtils.setField(subject, "id", 11L);
        subject.setSubjectCode("CS303");
        subject.setSubjectName("Networks");
        subject.setSubjectType(SubjectType.THEORY);
        subject.setSemester(3);
        subject.setActive(true);
        facultySubject = new FacultySubject();
        ReflectionTestUtils.setField(facultySubject, "id", 20L);
        facultySubject.setFaculty(faculty);
        facultySubject.setSubject(subject);
        facultySubject.setAcademicYear("2026-2027");
        facultySubject.setSemester(3);
    }

    @Test
    void facultyCreatesOwnSession() {
        when(facultySubjectRepository.findById(20L)).thenReturn(Optional.of(facultySubject));
        when(sessionRepository.existsByFacultySubject_IdAndSessionDateAndSessionNumber(
                20L, LocalDate.now().plusDays(1), 1)).thenReturn(false);
        when(sessionRepository.saveAndFlush(any(AttendanceSession.class))).thenAnswer(invocation -> {
            AttendanceSession session = invocation.getArgument(0);
            ReflectionTestUtils.setField(session, "id", 41L);
            return session;
        });
        stubResponseAggregates(41L);

        var response = service.createSession(request(1), "faculty@example.com", false);
        assertEquals(AttendanceSessionStatus.OPEN, response.status());
        assertEquals(20L, response.facultySubjectId());
        assertEquals(3, response.semester());
        assertEquals("Networks", response.subjectName());
        assertTrue(response.sessionCode().matches("CSIT-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}"));
    }

    @Test
    void facultyCannotCreateSessionForAnotherFacultyAssignment() {
        User otherUser = new User("Other", "other@example.com", "hash", Role.FACULTY);
        faculty.setUser(otherUser);
        when(facultySubjectRepository.findById(20L)).thenReturn(Optional.of(facultySubject));
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.createSession(request(1), "faculty@example.com", false))
                .getStatusCode().value());
    }

    @Test
    void rejectsInactiveSubjectBadTimeAndDuplicateSession() {
        when(facultySubjectRepository.findById(20L)).thenReturn(Optional.of(facultySubject));
        subject.setActive(false);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.createSession(request(1), "faculty@example.com", false))
                .getStatusCode().value());
        subject.setActive(true);
        subject.setSemester(4);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.createSession(request(1), "faculty@example.com", false))
                .getStatusCode().value());
        subject.setSemester(3);
        AttendanceSessionRequest badTime = request(1);
        badTime.setEndTime(LocalTime.of(9, 0));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.createSession(badTime, "faculty@example.com", false))
                .getStatusCode().value());
        when(sessionRepository.existsByFacultySubject_IdAndSessionDateAndSessionNumber(
                20L, LocalDate.now().plusDays(1), 1)).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.createSession(request(1), "faculty@example.com", false))
                .getStatusCode().value());
    }

    @Test
    void translatesConcurrentSessionConstraintViolation() {
        when(facultySubjectRepository.findById(20L)).thenReturn(Optional.of(facultySubject));
        when(sessionRepository.existsByFacultySubject_IdAndSessionDateAndSessionNumber(
                20L, LocalDate.now().plusDays(1), 1)).thenReturn(false);
        var violation = new ConstraintViolationException("duplicate",
                new java.sql.SQLException("duplicate", "23505"), UNIQUE_CONSTRAINT);
        when(sessionRepository.saveAndFlush(any(AttendanceSession.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate", violation));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.createSession(request(1), "faculty@example.com", false))
                .getStatusCode().value());
    }

    @Test
    void missingSessionReturns404AndAdminCanReopen() {
        when(sessionRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.updateSessionStatus(99L, AttendanceSessionStatus.CLOSED, "admin@example.com", true))
                .getStatusCode().value());
        AttendanceSession session = session(40L);
        session.setStatus(AttendanceSessionStatus.CLOSED);
        when(sessionRepository.findByIdForUpdate(40L)).thenReturn(Optional.of(session));
        when(sessionRepository.saveAndFlush(session)).thenReturn(session);
        stubResponseAggregates(40L);
        assertEquals(AttendanceSessionStatus.OPEN, service.updateSessionStatus(
                40L, AttendanceSessionStatus.OPEN, "admin@example.com", true).status());
    }

    @Test
    void facultyCanCloseOwnSessionButCannotReopenIt() {
        AttendanceSession session = session(40L);
        when(sessionRepository.findByIdForUpdate(40L)).thenReturn(Optional.of(session));
        stubResponseAggregates(40L);
        when(sessionRepository.saveAndFlush(session)).thenReturn(session);
        var closed = service.updateSessionStatus(40L, AttendanceSessionStatus.CLOSED,
                "faculty@example.com", false);
        assertEquals(AttendanceSessionStatus.CLOSED, closed.status());
        assertTrue(closed.finalizedAt() != null);
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.updateSessionStatus(40L, AttendanceSessionStatus.OPEN,
                        "faculty@example.com", false)).getStatusCode().value());
    }

    @Test
    void newSessionCanBeScopedToActiveMatchingClass() {
        ClassSection section = new ClassSection();
        ReflectionTestUtils.setField(section, "id", 30L);
        section.setClassName("CI-3");
        section.setSemester(3);
        section.setAcademicYear("2026-2027");
        section.setActive(true);
        AttendanceSessionRequest request = request(1);
        request.setClassSectionId(30L);
        when(facultySubjectRepository.findById(20L)).thenReturn(Optional.of(facultySubject));
        when(classSectionRepository.findById(30L)).thenReturn(Optional.of(section));
        when(sessionRepository.existsByFacultySubject_IdAndSessionDateAndSessionNumber(
                20L, LocalDate.now().plusDays(1), 1)).thenReturn(false);
        when(sessionRepository.saveAndFlush(any(AttendanceSession.class))).thenAnswer(invocation -> {
            AttendanceSession session = invocation.getArgument(0);
            ReflectionTestUtils.setField(session, "id", 42L);
            return session;
        });
        stubResponseAggregates(42L);
        when(studentSemesterRepository.findByClassAndAcademicPeriod(30L, "2026-2027", 3))
                .thenReturn(List.of());

        var response = service.createSession(request, "faculty@example.com", false);
        assertEquals(30L, response.classSectionId());
        assertEquals("CI-3", response.className());
    }

    @Test
    void retrievesSessionsByIdAndDateWithinFacultyScope() {
        AttendanceSession session = session(40L);
        when(sessionRepository.findById(40L)).thenReturn(Optional.of(session));
        when(facultyRepository.findByUser_Email("faculty@example.com")).thenReturn(Optional.of(faculty));
        when(sessionRepository.findByFacultySubject_Faculty_IdAndSessionDateOrderByStartTimeAsc(
                4L, LocalDate.now().plusDays(1))).thenReturn(List.of(session));
        stubResponseAggregates(40L);

        assertEquals(40L, service.getSessionById(40L, "faculty@example.com", false).id());
        assertEquals(1, service.getSessionsByDate(LocalDate.now().plusDays(1),
                "faculty@example.com", false).size());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.getSessionById(40L, "other@example.com", false)).getStatusCode().value());
    }

    private AttendanceSessionRequest request(int number) {
        AttendanceSessionRequest request = new AttendanceSessionRequest();
        request.setFacultySubjectId(20L);
        request.setSessionDate(LocalDate.now().plusDays(1));
        request.setSessionNumber(number);
        request.setStartTime(LocalTime.of(9, 0));
        request.setEndTime(LocalTime.of(10, 0));
        return request;
    }

    private AttendanceSession session(Long id) {
        AttendanceSession session = new AttendanceSession();
        ReflectionTestUtils.setField(session, "id", id);
        session.setFacultySubject(facultySubject);
        session.setSessionDate(LocalDate.now().plusDays(1));
        session.setSessionNumber(1);
        session.setStartTime(LocalTime.of(9, 0));
        session.setStatus(AttendanceSessionStatus.OPEN);
        return session;
    }

    private void stubResponseAggregates(Long sessionId) {
        org.mockito.Mockito.lenient().when(recordRepository.countStatusesBySessionIds(List.of(sessionId),
                AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, AttendanceStatus.LATE)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(recordRepository.findByAttendanceSession_IdOrderByStudentSemester_Student_EnrollmentNumberAsc(
                sessionId)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(studentSemesterRepository.findBySemesterAndAcademicYearOrderByStudent_EnrollmentNumberAsc(
                3, "2026-2027")).thenReturn(List.of());
    }
}

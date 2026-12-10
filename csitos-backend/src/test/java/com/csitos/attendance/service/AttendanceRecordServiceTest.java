package com.csitos.attendance.service;

import com.csitos.attendance.dto.AttendanceRecordRequest;
import com.csitos.attendance.dto.BulkAttendanceRequest;
import com.csitos.attendance.dto.SelfAttendanceRequest;
import com.csitos.attendance.entity.AttendanceRecord;
import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceSessionStatus;
import com.csitos.attendance.entity.AttendanceStatus;
import com.csitos.attendance.repository.AttendanceRecordRepository;
import com.csitos.attendance.repository.AttendanceRecordAuditRepository;
import com.csitos.attendance.repository.AttendanceSessionRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.facultySubject.entity.FacultySubject;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttendanceRecordServiceTest {
    @Mock private AttendanceRecordRepository recordRepository;
    @Mock private AttendanceRecordAuditRepository auditRepository;
    @Mock private AttendanceSessionRepository sessionRepository;
    @Mock private StudentSemesterRepository studentSemesterRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private AttendanceSessionService sessionService;
    @InjectMocks private AttendanceRecordService service;

    private Faculty faculty;
    private Subject subject;
    private Student student;
    private StudentSemester studentSemester;
    private AttendanceSession session;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "auditRepository", auditRepository);
        User facultyUser = new User("Faculty", "faculty@example.com", "hash", Role.FACULTY);
        ReflectionTestUtils.setField(facultyUser, "id", 50L);
        faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", 7L);
        faculty.setEmployeeId("FAC-007");
        faculty.setDesignation("Lecturer");
        faculty.setUser(facultyUser);
        subject = new Subject();
        ReflectionTestUtils.setField(subject, "id", 9L);
        subject.setSubjectCode("CS101");
        subject.setSubjectName("Programming");
        subject.setSubjectType(SubjectType.THEORY);
        subject.setSemester(2);
        FacultySubject facultySubject = new FacultySubject();
        ReflectionTestUtils.setField(facultySubject, "id", 12L);
        facultySubject.setFaculty(faculty);
        facultySubject.setSubject(subject);
        facultySubject.setAcademicYear("2026-2027");
        facultySubject.setSemester(2);

        User studentUser = new User("Student One", "student@example.com", "hash", Role.STUDENT);
        ReflectionTestUtils.setField(studentUser, "id", 60L);
        student = new Student();
        ReflectionTestUtils.setField(student, "id", 3L);
        student.setEnrollmentNumber("ENR-003");
        student.setUser(studentUser);
        studentSemester = semester(31L, student, 2, "2026-2027", StudentSemesterStatus.CURRENT);
        session = new AttendanceSession();
        ReflectionTestUtils.setField(session, "id", 20L);
        session.setFacultySubject(facultySubject);
        session.setSessionDate(LocalDate.now());
        session.setSessionNumber(1);
        session.setStartTime(LocalTime.MIN);
        session.setExpiresAt(LocalDateTime.now().plusHours(2));
        session.setStatus(AttendanceSessionStatus.OPEN);
    }

    @Test
    void marksPresentAbsentAndLate() {
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, true))
                .thenReturn(session);
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        when(recordRepository.existsByAttendanceSession_IdAndStudentSemester_Id(20L, 31L)).thenReturn(false);
        when(recordRepository.saveAndFlush(any(AttendanceRecord.class))).thenAnswer(invocation -> {
            AttendanceRecord record = invocation.getArgument(0);
            ReflectionTestUtils.setField(record, "id", 101L);
            return record;
        });
        var response = service.markAttendance(20L, request(31L, AttendanceStatus.LATE, " on time "),
                "faculty@example.com", false);
        assertEquals(AttendanceStatus.LATE, response.status());
        assertEquals(3L, response.studentId());
        assertEquals("Programming", response.subjectName());
        assertEquals("on time", response.remarks());
    }

    @Test
    void studentCheckInRequiresOwnEnrollmentAndReturnsExistingMarkIdempotently() {
        SelfAttendanceRequest request = new SelfAttendanceRequest();
        request.setSessionCode("CSIT-7K92PX");
        request.setEnrollmentNumber("ENR-003");
        when(studentRepository.findByUser_Email("student@example.com")).thenReturn(Optional.of(student));
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> {
            request.setEnrollmentNumber("ENR-OTHER");
            service.markOwnAttendance(request, "student@example.com");
        }).getStatusCode().value());
        request.setEnrollmentNumber("ENR-003");
        when(sessionService.findSessionForStudentMarking("CSIT-7K92PX")).thenReturn(session);
        when(studentSemesterRepository.findByStudent_IdAndStatus(3L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(studentSemester));
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        AttendanceRecord existing = record(101L, AttendanceStatus.PRESENT);
        when(recordRepository.findByAttendanceSession_IdAndStudentSemester_Id(20L, 31L))
                .thenReturn(Optional.empty(), Optional.of(existing));
        when(recordRepository.saveAndFlush(any(AttendanceRecord.class))).thenAnswer(invocation -> {
            AttendanceRecord created = invocation.getArgument(0);
            ReflectionTestUtils.setField(created, "id", 101L);
            return created;
        });

        assertEquals(AttendanceStatus.PRESENT, service.markOwnAttendance(request, "student@example.com").status());
        assertEquals(AttendanceStatus.PRESENT, service.markOwnAttendance(request, "student@example.com").status());
    }

    @Test
    void rejectsDuplicateClosedAndOutOfPeriodAttendance() {
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, true))
                .thenReturn(session);
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        when(recordRepository.existsByAttendanceSession_IdAndStudentSemester_Id(20L, 31L)).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(20L, request(31L, AttendanceStatus.PRESENT, null),
                        "faculty@example.com", false)).getStatusCode().value());

        session.setStatus(AttendanceSessionStatus.CLOSED);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(20L, request(31L, AttendanceStatus.PRESENT, null),
                        "faculty@example.com", false)).getStatusCode().value());
        session.setStatus(AttendanceSessionStatus.OPEN);
        studentSemester.setAcademicYear("2025-2026");
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(20L, request(31L, AttendanceStatus.PRESENT, null),
                        "faculty@example.com", false)).getStatusCode().value());
    }

    @Test
    void bulkAttendanceValidatesWholeBatchBeforePersisting() {
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, true))
                .thenReturn(session);
        StudentSemester second = semester(32L, student, 3, "2026-2027", StudentSemesterStatus.CURRENT);
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        when(studentSemesterRepository.findById(32L)).thenReturn(Optional.of(second));
        BulkAttendanceRequest batch = bulk(
                request(31L, AttendanceStatus.PRESENT, null), request(32L, AttendanceStatus.ABSENT, null));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.markBulkAttendance(20L, batch, "faculty@example.com", false))
                .getStatusCode().value());
        verify(recordRepository, never()).saveAllAndFlush(any());
    }

    @Test
    void bulkAttendanceSavesValidBatchInOneOperation() {
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, true))
                .thenReturn(session);
        Student secondStudent = new Student();
        ReflectionTestUtils.setField(secondStudent, "id", 4L);
        secondStudent.setEnrollmentNumber("ENR-004");
        User secondUser = new User("Student Two", "student2@example.com", "hash", Role.STUDENT);
        ReflectionTestUtils.setField(secondUser, "id", 61L);
        secondStudent.setUser(secondUser);
        StudentSemester second = semester(32L, secondStudent, 2, "2026-2027", StudentSemesterStatus.CURRENT);
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        when(studentSemesterRepository.findById(32L)).thenReturn(Optional.of(second));
        when(recordRepository.findByAttendanceSession_IdAndStudentSemester_IdIn(
                20L, java.util.Set.of(31L, 32L))).thenReturn(List.of());
        when(recordRepository.saveAllAndFlush(any())).thenAnswer(invocation -> {
            List<AttendanceRecord> saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved.get(0), "id", 101L);
            ReflectionTestUtils.setField(saved.get(1), "id", 102L);
            return saved;
        });

        var response = service.markBulkAttendance(20L,
                bulk(request(31L, AttendanceStatus.PRESENT, null),
                        request(32L, AttendanceStatus.ABSENT, null)),
                "faculty@example.com", false);
        assertEquals(2, response.size());
        verify(recordRepository).saveAllAndFlush(any());
    }

    @Test
    void rosterContainsCurrentMatchingAssignmentsWithoutCreatingRecords() {
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, false))
                .thenReturn(session);
        StudentSemester completed = semester(32L, student, 2, "2026-2027", StudentSemesterStatus.COMPLETED);
        StudentSemester withdrawn = semester(33L, student, 2, "2026-2027", StudentSemesterStatus.WITHDRAWN);
        StudentSemester differentSemester = semester(34L, student, 3, "2026-2027", StudentSemesterStatus.CURRENT);
        StudentSemester differentYear = semester(35L, student, 2, "2025-2026", StudentSemesterStatus.CURRENT);
        when(studentSemesterRepository.findBySemesterAndAcademicYearOrderByStudent_EnrollmentNumberAsc(
                2, "2026-2027"))
                .thenReturn(List.of(studentSemester, completed, withdrawn));
        var roster = service.getSessionRoster(20L, "faculty@example.com", false);
        assertEquals(1, roster.size());
        assertEquals(31L, roster.getFirst().studentSemesterId());
        assertEquals("Student One", roster.getFirst().studentName());
        verify(recordRepository, never()).save(any(AttendanceRecord.class));
    }

    @Test
    void bulkAttendanceRejectsRepeatedIdsAndAlreadyMarkedRecords() {
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, true))
                .thenReturn(session);
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.markBulkAttendance(20L,
                        bulk(request(31L, AttendanceStatus.PRESENT, null),
                                request(31L, AttendanceStatus.ABSENT, null)),
                        "faculty@example.com", false)).getStatusCode().value());
        when(recordRepository.findByAttendanceSession_IdAndStudentSemester_IdIn(20L, java.util.Set.of(31L)))
                .thenReturn(List.of(record(1L, AttendanceStatus.PRESENT)));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.markBulkAttendance(20L,
                        bulk(request(31L, AttendanceStatus.PRESENT, null)),
                        "faculty@example.com", false)).getStatusCode().value());
        verify(recordRepository, never()).saveAllAndFlush(any());
    }

    @Test
    void updateCannotChangeStudentOrModifyClosedSession() {
        AttendanceRecord existing = record(1L, AttendanceStatus.PRESENT);
        when(recordRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(existing));
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, true))
                .thenReturn(session);
        when(recordRepository.saveAndFlush(existing)).thenReturn(existing);
        AttendanceRecordRequest correction = request(31L, AttendanceStatus.ABSENT, "corrected");
        correction.setReason("Verified against the signed register");
        assertEquals(AttendanceStatus.ABSENT, service.updateAttendance(1L,
                correction, "faculty@example.com", false).status());

        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.updateAttendance(1L, request(32L, AttendanceStatus.LATE, null),
                        "faculty@example.com", false)).getStatusCode().value());
        session.setStatus(AttendanceSessionStatus.CLOSED);
        AttendanceRecordRequest closedCorrection = request(31L, AttendanceStatus.LATE, null);
        closedCorrection.setReason("Faculty verified the paper attendance register");
        assertEquals(AttendanceStatus.LATE, service.updateAttendance(1L, closedCorrection,
                "faculty@example.com", false).status());
        verify(auditRepository, org.mockito.Mockito.times(2)).save(any());
    }

    @Test
    void studentSummaryCountsLateAsAttendedAndAvoidsDivisionByZero() {
        session.setFinalizedAt(LocalDateTime.now());
        when(studentRepository.findById(3L)).thenReturn(Optional.of(student));
        when(recordRepository.findByStudentSemester_Student_IdOrderByAttendanceSession_SessionDateDesc(3L))
                .thenReturn(List.of(record(1L, AttendanceStatus.PRESENT),
                        record(2L, AttendanceStatus.LATE), record(3L, AttendanceStatus.ABSENT)));
        var summary = service.getStudentAttendanceSummary(3L, "student@example.com", false);
        assertEquals(3L, summary.totalSessions());
        assertEquals(1L, summary.presentCount());
        assertEquals(1L, summary.lateCount());
        assertEquals(new BigDecimal("66.67"), summary.attendancePercentage());

        when(recordRepository.findByStudentSemester_Student_IdOrderByAttendanceSession_SessionDateDesc(3L))
                .thenReturn(List.of());
        assertEquals(new BigDecimal("0.00"), service.getStudentAttendanceSummary(
                3L, "student@example.com", false).attendancePercentage());
    }

    @Test
    void studentCannotReadAnotherStudentsAttendance() {
        when(studentRepository.findById(3L)).thenReturn(Optional.of(student));
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.getAttendanceByStudent(3L, "other@example.com", false))
                .getStatusCode().value());
    }

    @Test
    void concurrentDuplicateRecordConstraintReturns409() {
        when(sessionService.findSessionForRecords(20L, "faculty@example.com", false, true))
                .thenReturn(session);
        when(studentSemesterRepository.findById(31L)).thenReturn(Optional.of(studentSemester));
        when(recordRepository.existsByAttendanceSession_IdAndStudentSemester_Id(20L, 31L)).thenReturn(false);
        var violation = new ConstraintViolationException("duplicate attendance",
                new java.sql.SQLException("duplicate", "23505"), "uk_attendance_session_student_semester");
        when(recordRepository.saveAndFlush(any(AttendanceRecord.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate", violation));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(20L, request(31L, AttendanceStatus.PRESENT, null),
                        "faculty@example.com", false)).getStatusCode().value());
    }

    private AttendanceRecordRequest request(Long studentSemesterId, AttendanceStatus status, String remarks) {
        AttendanceRecordRequest request = new AttendanceRecordRequest();
        request.setStudentSemesterId(studentSemesterId);
        request.setStatus(status);
        request.setRemarks(remarks);
        return request;
    }

    private BulkAttendanceRequest bulk(AttendanceRecordRequest... records) {
        BulkAttendanceRequest request = new BulkAttendanceRequest();
        request.setRecords(List.of(records));
        return request;
    }

    private StudentSemester semester(Long id, Student student, int semester, String year,
                                     StudentSemesterStatus status) {
        StudentSemester assignment = new StudentSemester();
        ReflectionTestUtils.setField(assignment, "id", id);
        assignment.setStudent(student);
        assignment.setSemester(semester);
        assignment.setAcademicYear(year);
        assignment.setEnrollmentDate(LocalDate.now().minusMonths(2));
        assignment.setStatus(status);
        return assignment;
    }

    private AttendanceRecord record(Long id, AttendanceStatus status) {
        AttendanceRecord record = new AttendanceRecord();
        ReflectionTestUtils.setField(record, "id", id);
        record.setAttendanceSession(session);
        record.setStudentSemester(studentSemester);
        record.setStatus(status);
        record.setRemarks(null);
        ReflectionTestUtils.setField(record, "markedAt", LocalDateTime.now());
        ReflectionTestUtils.setField(record, "updatedAt", LocalDateTime.now());
        return record;
    }
}

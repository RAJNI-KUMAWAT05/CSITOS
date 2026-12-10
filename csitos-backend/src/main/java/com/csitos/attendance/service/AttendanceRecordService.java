package com.csitos.attendance.service;

import com.csitos.attendance.dto.AttendanceRecordRequest;
import com.csitos.attendance.dto.AttendanceRecordResponse;
import com.csitos.attendance.dto.AttendanceRosterEntry;
import com.csitos.attendance.dto.AttendanceSummaryResponse;
import com.csitos.attendance.dto.BulkAttendanceRequest;
import com.csitos.attendance.dto.SubjectAttendanceReportResponse;
import com.csitos.attendance.dto.SelfAttendanceRequest;
import com.csitos.attendance.entity.AttendanceRecord;
import com.csitos.attendance.entity.AttendanceRecordAudit;
import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceSessionStatus;
import com.csitos.attendance.entity.AttendanceStatus;
import com.csitos.attendance.repository.AttendanceRecordRepository;
import com.csitos.attendance.repository.AttendanceRecordAuditRepository;
import com.csitos.attendance.repository.AttendanceSessionRepository;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.user.entity.Role;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AttendanceRecordService {
    private static final String RECORD_UNIQUE_CONSTRAINT = "uk_attendance_session_student_semester";

    private final AttendanceRecordRepository recordRepository;
    private final AttendanceSessionRepository sessionRepository;
    private final StudentSemesterRepository studentSemesterRepository;
    private final StudentRepository studentRepository;
    private final SubjectRepository subjectRepository;
    private final AttendanceSessionService sessionService;
    @Autowired private AttendanceRecordAuditRepository auditRepository;

    public AttendanceRecordService(AttendanceRecordRepository recordRepository,
                                   AttendanceSessionRepository sessionRepository,
                                   StudentSemesterRepository studentSemesterRepository,
                                   StudentRepository studentRepository,
                                   SubjectRepository subjectRepository,
                                   AttendanceSessionService sessionService) {
        this.recordRepository = recordRepository;
        this.sessionRepository = sessionRepository;
        this.studentSemesterRepository = studentSemesterRepository;
        this.studentRepository = studentRepository;
        this.subjectRepository = subjectRepository;
        this.sessionService = sessionService;
    }

    @Transactional(readOnly = true)
    public List<AttendanceRosterEntry> getSessionRoster(Long sessionId, String requesterEmail, boolean admin) {
        AttendanceSession session = sessionService.findSessionForRecords(sessionId, requesterEmail, admin, false);
        List<StudentSemester> eligible = session.getClassSection() == null
                ? studentSemesterRepository.findBySemesterAndAcademicYearOrderByStudent_EnrollmentNumberAsc(
                        session.getFacultySubject().getSemester(), session.getFacultySubject().getAcademicYear())
                : studentSemesterRepository.findByClassAndAcademicPeriod(session.getClassSection().getId(),
                        session.getFacultySubject().getAcademicYear(), session.getFacultySubject().getSemester());
        return eligible
                .stream().filter(assignment -> eligibleAtSession(assignment, session))
                .map(AttendanceRosterEntry::new).toList();
    }

    @Transactional
    public AttendanceRecordResponse markAttendance(
            Long sessionId, AttendanceRecordRequest request, String requesterEmail, boolean admin) {
        validateRequest(request);
        AttendanceSession session = openOwnedSession(sessionId, requesterEmail, admin);
        StudentSemester studentSemester = validateStudentSemester(session, request.getStudentSemesterId());
        if (recordRepository.existsByAttendanceSession_IdAndStudentSemester_Id(sessionId, studentSemester.getId())) {
            throw duplicateRecord();
        }
        AttendanceRecord record = new AttendanceRecord();
        record.setAttendanceSession(session);
        record.setStudentSemester(studentSemester);
        record.setStatus(request.getStatus());
        record.setRemarks(trimToNull(request.getRemarks()));
        return save(record);
    }

    @Transactional
    public AttendanceRecordResponse markOwnAttendance(SelfAttendanceRequest request, String requesterEmail) {
        if (request == null || request.getSessionCode() == null || request.getEnrollmentNumber() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session code and enrollment number are required");
        }
        Student student = studentRepository.findByUser_Email(requesterEmail).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Your account is not linked to a student profile"));
        if (student.getUser() == null || student.getUser().getRole() != Role.STUDENT
                || !student.getEnrollmentNumber().equalsIgnoreCase(request.getEnrollmentNumber().trim())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The enrollment number must match your own student profile");
        }
        AttendanceSession session = sessionService.findSessionForStudentMarking(request.getSessionCode());
        StudentSemester current = studentSemesterRepository.findByStudent_IdAndStatus(
                student.getId(), StudentSemesterStatus.CURRENT).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.CONFLICT,
                        "You do not have a current semester assignment for this session"));
        StudentSemester eligible = validateStudentSemester(session, current.getId());
        AttendanceRecord existing = recordRepository.findByAttendanceSession_IdAndStudentSemester_Id(
                session.getId(), eligible.getId()).orElse(null);
        if (existing != null) return new AttendanceRecordResponse(existing);
        AttendanceRecord record = new AttendanceRecord();
        record.setAttendanceSession(session);
        record.setStudentSemester(eligible);
        record.setStatus(AttendanceStatus.PRESENT);
        return save(record);
    }

    @Transactional
    public List<AttendanceRecordResponse> markBulkAttendance(
            Long sessionId, BulkAttendanceRequest request, String requesterEmail, boolean admin) {
        if (request == null || request.getRecords() == null || request.getRecords().isEmpty()
                || request.getRecords().size() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attendance batch must contain 1 to 500 records");
        }
        AttendanceSession session = openOwnedSession(sessionId, requesterEmail, admin);
        Set<Long> ids = new HashSet<>();
        List<StudentSemester> assignments = new ArrayList<>(request.getRecords().size());
        for (AttendanceRecordRequest item : request.getRecords()) {
            validateRequest(item);
            if (!ids.add(item.getStudentSemesterId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "The same student-semester assignment appears more than once in the batch");
            }
            assignments.add(validateStudentSemester(session, item.getStudentSemesterId()));
        }
        if (!recordRepository.findByAttendanceSession_IdAndStudentSemester_IdIn(sessionId, ids).isEmpty()) {
            throw duplicateRecord();
        }

        List<AttendanceRecord> records = new ArrayList<>(assignments.size());
        for (int i = 0; i < assignments.size(); i++) {
            AttendanceRecordRequest item = request.getRecords().get(i);
            AttendanceRecord record = new AttendanceRecord();
            record.setAttendanceSession(session);
            record.setStudentSemester(assignments.get(i));
            record.setStatus(item.getStatus());
            record.setRemarks(trimToNull(item.getRemarks()));
            records.add(record);
        }
        try {
            return recordRepository.saveAllAndFlush(records).stream().map(AttendanceRecordResponse::new).toList();
        } catch (DataIntegrityViolationException exception) {
            throw translateDuplicate(exception);
        }
    }

    @Transactional
    public AttendanceRecordResponse updateAttendance(
            Long recordId, AttendanceRecordRequest request, String requesterEmail, boolean admin) {
        validateRequest(request);
        AttendanceRecord initial = recordRepository.findByIdWithDetails(recordId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Attendance record not found"));
        Long sessionId = initial.getAttendanceSession().getId();
        AttendanceSession session = sessionService.findSessionForRecords(sessionId, requesterEmail, admin, true);
        AttendanceRecord record = recordRepository.findByIdWithDetails(recordId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Attendance record not found"));
        if (!record.getStudentSemester().getId().equals(request.getStudentSemesterId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Attendance updates cannot change the student-semester assignment");
        }
        StudentSemester assignment = record.getStudentSemester();
        if (!assignment.getAcademicYear().equals(session.getFacultySubject().getAcademicYear())
                || !assignment.getSemester().equals(session.getFacultySubject().getSemester())
                || assignment.getStudent().getUser() == null
                || assignment.getStudent().getUser().getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The attendance record does not match the session eligibility period");
        }
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A reason is required for manual attendance corrections");
        }
        if (record.getStatus() != request.getStatus()) {
            AttendanceRecordAudit audit = new AttendanceRecordAudit();
            audit.setAttendanceRecord(record);
            audit.setPreviousStatus(record.getStatus());
            audit.setNewStatus(request.getStatus());
            audit.setChangedByEmail(requesterEmail);
            audit.setReason(request.getReason().trim());
            auditRepository.save(audit);
        }
        record.setStatus(request.getStatus());
        record.setRemarks(trimToNull(request.getRemarks()));
        return save(record);
    }

    @Transactional(readOnly = true)
    public List<AttendanceRecordResponse> getAttendanceBySession(
            Long sessionId, String requesterEmail, boolean admin) {
        sessionService.findSessionForRecords(sessionId, requesterEmail, admin, false);
        return responses(recordRepository.findByAttendanceSession_IdOrderByStudentSemester_Student_EnrollmentNumberAsc(
                sessionId));
    }

    @Transactional(readOnly = true)
    public List<AttendanceRecordResponse> getAttendanceByStudent(
            Long studentId, String requesterEmail, boolean admin) {
        Student student = findStudent(studentId);
        requireStudentOwner(student, requesterEmail, admin);
        return responses(recordRepository.findByStudentSemester_Student_IdOrderByAttendanceSession_SessionDateDesc(
                studentId));
    }

    @Transactional(readOnly = true)
    public AttendanceSummaryResponse getStudentAttendanceSummary(
            Long studentId, String requesterEmail, boolean admin) {
        Student student = findStudent(studentId);
        requireStudentOwner(student, requesterEmail, admin);
        List<AttendanceRecord> records = recordRepository
                .findByStudentSemester_Student_IdOrderByAttendanceSession_SessionDateDesc(studentId).stream()
                .filter(record -> record.getAttendanceSession().getFinalizedAt() != null).toList();
        long present = records.stream().filter(r -> r.getStatus() == AttendanceStatus.PRESENT).count();
        long absent = records.stream().filter(r -> r.getStatus() == AttendanceStatus.ABSENT).count();
        long late = records.stream().filter(r -> r.getStatus() == AttendanceStatus.LATE).count();
        StudentSemester current = studentSemesterRepository.findByStudent_IdAndStatus(
                studentId, StudentSemesterStatus.CURRENT).orElse(null);
        return new AttendanceSummaryResponse(student.getId(), student.getUser().getFullName(),
                student.getEnrollmentNumber(), current == null ? null : current.getSemester(),
                current == null ? null : current.getAcademicYear(), records.size(), present, absent, late,
                percentage(present + late, records.size()));
    }

    @Transactional(readOnly = true)
    public SubjectAttendanceReportResponse getSubjectAttendanceReport(Long subjectId) {
        Subject subject = subjectRepository.findById(subjectId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
        List<AttendanceRecord> records = recordRepository
                .findByAttendanceSession_FacultySubject_Subject_IdOrderByAttendanceSession_SessionDateDesc(subjectId);
        List<AttendanceRecord> finalizedRecords = records.stream()
                .filter(record -> record.getAttendanceSession().getFinalizedAt() != null).toList();
        long present = finalizedRecords.stream().filter(r -> r.getStatus() == AttendanceStatus.PRESENT).count();
        long absent = finalizedRecords.stream().filter(r -> r.getStatus() == AttendanceStatus.ABSENT).count();
        long late = finalizedRecords.stream().filter(r -> r.getStatus() == AttendanceStatus.LATE).count();
        long finalizedSessions = sessionRepository.findByFacultySubject_Subject_IdOrderBySessionDateDescStartTimeDesc(subjectId)
                .stream().filter(session -> session.getFinalizedAt() != null).count();
        return new SubjectAttendanceReportResponse(subject.getId(), subject.getSubjectCode(), subject.getSubjectName(),
                finalizedSessions, finalizedRecords.size(), present, absent, late,
                percentage(present + late, finalizedRecords.size()));
    }

    @Transactional(readOnly = true)
    public SubjectAttendanceReportResponse getSubjectAttendanceReport(
            Long subjectId, String requesterEmail, boolean admin) {
        sessionService.requireFacultyCanViewSubject(subjectId, requesterEmail, admin);
        if (admin) return getSubjectAttendanceReport(subjectId);
        Subject subject = subjectRepository.findById(subjectId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
        Set<Long> allowedSessions = sessionService.getSessionsBySubject(subjectId, requesterEmail, false).stream()
                .filter(session -> session.finalizedAt() != null).map(session -> session.id())
                .collect(java.util.stream.Collectors.toSet());
        List<AttendanceRecord> records = recordRepository
                .findByAttendanceSession_FacultySubject_Subject_IdOrderByAttendanceSession_SessionDateDesc(subjectId)
                .stream().filter(record -> record.getAttendanceSession().getFinalizedAt() != null)
                .filter(record -> allowedSessions.contains(record.getAttendanceSession().getId())).toList();
        long present = records.stream().filter(record -> record.getStatus() == AttendanceStatus.PRESENT).count();
        long absent = records.stream().filter(record -> record.getStatus() == AttendanceStatus.ABSENT).count();
        long late = records.stream().filter(record -> record.getStatus() == AttendanceStatus.LATE).count();
        return new SubjectAttendanceReportResponse(subject.getId(), subject.getSubjectCode(), subject.getSubjectName(),
                allowedSessions.size(), records.size(), present, absent, late,
                percentage(present + late, records.size()));
    }

    private AttendanceSession openOwnedSession(Long sessionId, String requesterEmail, boolean admin) {
        AttendanceSession session = sessionService.findSessionForRecords(sessionId, requesterEmail, admin, true);
        if (session.getStatus() != AttendanceSessionStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Attendance session is closed");
        }
        java.time.LocalDateTime now = com.csitos.attendance.util.AttendanceTime.now();
        if (now.isBefore(session.getSessionDate().atTime(session.getStartTime()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This attendance session has not started yet");
        }
        if (session.getExpiresAt() == null || !now.isBefore(session.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This attendance session has expired");
        }
        return session;
    }

    private StudentSemester validateStudentSemester(AttendanceSession session, Long assignmentId) {
        StudentSemester assignment = studentSemesterRepository.findById(assignmentId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student-semester assignment not found"));
        if (assignment.getStatus() != StudentSemesterStatus.CURRENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Attendance can only be marked for CURRENT student-semester assignments");
        }
        if (assignment.getStudent() == null || assignment.getStudent().getUser() == null
                || assignment.getStudent().getUser().getId() == null
                || assignment.getStudent().getUser().getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Student-semester assignment must belong to a STUDENT user");
        }
        if (!assignment.getAcademicYear().equals(session.getFacultySubject().getAcademicYear())
                || !assignment.getSemester().equals(session.getFacultySubject().getSemester())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Student is not enrolled in the session academic year and semester");
        }
        if (session.getClassSection() != null && !studentSemesterRepository.existsActiveClassAssignment(
                assignment.getStudent().getId(), session.getClassSection().getId(),
                session.getFacultySubject().getAcademicYear())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You are not assigned to this class for the session academic year");
        }
        return assignment;
    }

    private boolean eligibleAtSession(StudentSemester assignment, AttendanceSession session) {
        java.time.LocalDateTime startsAt = session.getSessionDate().atTime(session.getStartTime());
        java.time.LocalDateTime enrollmentCutoff = (session.getCreatedAt() != null && session.getCreatedAt().isAfter(startsAt))
                ? session.getCreatedAt()
                : startsAt.withSecond(59).withNano(999_999_999);
        if (assignment.getEnrollmentDate().isAfter(session.getSessionDate())
                || assignment.getCreatedAt() != null && assignment.getCreatedAt().isAfter(enrollmentCutoff)) return false;
        return assignment.getStatus() == StudentSemesterStatus.CURRENT
                || assignment.getUpdatedAt() != null && assignment.getUpdatedAt().isAfter(startsAt);
    }

    private Student findStudent(Long studentId) {
        Student student = studentRepository.findById(studentId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        if (student.getUser() == null || student.getUser().getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Student record must be linked to a STUDENT user");
        }
        return student;
    }

    private void requireStudentOwner(Student student, String email, boolean admin) {
        if (!admin && (email == null || !student.getUser().getEmail().equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only access your own attendance");
        }
    }

    private void validateRequest(AttendanceRecordRequest request) {
        if (request == null || request.getStudentSemesterId() == null || request.getStudentSemesterId() <= 0
                || request.getStatus() == null
                || request.getRemarks() != null && request.getRemarks().length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid attendance record data");
        }
    }

    private AttendanceRecordResponse save(AttendanceRecord record) {
        try {
            return new AttendanceRecordResponse(recordRepository.saveAndFlush(record));
        } catch (DataIntegrityViolationException exception) {
            throw translateDuplicate(exception);
        }
    }

    private ResponseStatusException translateDuplicate(DataIntegrityViolationException exception) {
        if (RECORD_UNIQUE_CONSTRAINT.equalsIgnoreCase(violatedConstraint(exception))) {
            return duplicateRecord();
        }
        return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Attendance record could not be saved");
    }

    private String violatedConstraint(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())) return violation.getConstraintName();
        }
        return null;
    }

    private List<AttendanceRecordResponse> responses(List<AttendanceRecord> records) {
        return records.stream().map(AttendanceRecordResponse::new).toList();
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private BigDecimal percentage(long attended, long total) {
        if (total == 0) return BigDecimal.ZERO.setScale(2);
        return BigDecimal.valueOf(attended).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }

    private ResponseStatusException duplicateRecord() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Attendance is already marked for this student and session");
    }
}

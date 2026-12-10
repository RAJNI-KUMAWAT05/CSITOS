package com.csitos.attendance.service;

import com.csitos.attendance.dto.AttendanceSessionRequest;
import com.csitos.attendance.dto.AttendanceSessionResponse;
import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceSessionStatus;
import com.csitos.attendance.entity.AttendanceStatus;
import com.csitos.attendance.entity.AttendanceSessionType;
import com.csitos.attendance.entity.AttendanceRecord;
import com.csitos.attendance.repository.AttendanceRecordRepository;
import com.csitos.attendance.repository.AttendanceSessionRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.classroom.dto.ClassResponse;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.repository.ClassSectionRepository;
import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.user.entity.Role;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.SecureRandom;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AttendanceSessionService {
    private static final String SESSION_UNIQUE_CONSTRAINT = "uk_attendance_session_assignment_date_number";
    private static final String SESSION_CODE_CONSTRAINT = "uk_attendance_session_code";
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");
    private static final char[] CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AttendanceSessionRepository sessionRepository;
    private final AttendanceRecordRepository recordRepository;
    private final FacultySubjectRepository facultySubjectRepository;
    private final FacultyRepository facultyRepository;
    private final SubjectRepository subjectRepository;
    private final StudentSemesterRepository studentSemesterRepository;
    @Autowired private ClassSectionRepository classSectionRepository;

    public AttendanceSessionService(AttendanceSessionRepository sessionRepository,
                                    AttendanceRecordRepository recordRepository,
                                    FacultySubjectRepository facultySubjectRepository,
                                    FacultyRepository facultyRepository,
                                    SubjectRepository subjectRepository,
                                    StudentSemesterRepository studentSemesterRepository) {
        this.sessionRepository = sessionRepository;
        this.recordRepository = recordRepository;
        this.facultySubjectRepository = facultySubjectRepository;
        this.facultyRepository = facultyRepository;
        this.subjectRepository = subjectRepository;
        this.studentSemesterRepository = studentSemesterRepository;
    }

    @Transactional
    public AttendanceSessionResponse createSession(AttendanceSessionRequest request,
                                                   String requesterEmail, boolean admin) {
        validateRequest(request);
        FacultySubject facultySubject = facultySubjectRepository.findById(request.getFacultySubjectId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Faculty-subject assignment not found"));
        validateFacultySubject(facultySubject, requesterEmail, admin);
        if (!facultySubject.getSubject().isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inactive subjects cannot have sessions");
        }
        if (!facultySubject.getSubject().getSemester().equals(facultySubject.getSemester())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Faculty-subject assignment semester does not match the subject semester");
        }
        validateSessionDate(facultySubject.getAcademicYear(), request.getSessionDate());
        ClassSection classSection = null;
        if (request.getClassSectionId() != null) {
            classSection = classSectionRepository.findById(request.getClassSectionId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Class section not found"));
            if (!classSection.isActive()
                    || !classSection.getAcademicYear().equals(facultySubject.getAcademicYear())
                    || !classSection.getSemester().equals(facultySubject.getSemester())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Selected class must be active and match the subject semester and academic year");
            }
        }
        if (sessionRepository.existsByFacultySubject_IdAndSessionDateAndSessionNumber(
                facultySubject.getId(), request.getSessionDate(), request.getSessionNumber())) {
            throw duplicateSession();
        }
        AttendanceSession session = new AttendanceSession();
        session.setFacultySubject(facultySubject);
        session.setClassSection(classSection);
        session.setSessionDate(request.getSessionDate());
        session.setSessionNumber(request.getSessionNumber());
        session.setStartTime(request.getStartTime());
        session.setEndTime(request.getEndTime());
        int duration = request.getDurationMinutes() == null ? 90 : request.getDurationMinutes();
        session.setDurationMinutes(duration);
        session.setSessionType(request.getSessionType() == null ? AttendanceSessionType.THEORY : request.getSessionType());
        session.setTitle(trimToNull(request.getTitle()));
        session.setLocation(trimToNull(request.getLocation()));
        session.setExpiresAt(request.getSessionDate().atTime(request.getStartTime()).plusMinutes(duration));
        session.setCreatedByEmail(requesterEmail);
        session.setStatus(AttendanceSessionStatus.OPEN);
        String code = null;
        for (int attempt = 0; attempt < 5 && code == null; attempt++) {
            String candidate = generateSessionCode();
            if (!sessionRepository.existsBySessionCode(candidate)) code = candidate;
        }
        if (code == null) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "A unique attendance code could not be generated. Please try again.");
        session.setSessionCode(code);
        return save(session);
    }

    @Transactional(readOnly = true)
    public List<AttendanceSessionResponse> getAllSessions(String requesterEmail, boolean admin) {
        List<AttendanceSession> sessions;
        if (admin) {
            sessions = sessionRepository.findAllByOrderBySessionDateDescStartTimeDesc();
        } else {
            Long facultyId = ownFaculty(requesterEmail).getId();
            sessions = sessionRepository.findByFacultySubject_Faculty_IdOrderBySessionDateDescStartTimeDesc(facultyId);
        }
        return responses(sessions);
    }

    @Transactional(readOnly = true)
    public AttendanceSessionResponse getSessionById(Long id, String requesterEmail, boolean admin) {
        AttendanceSession session = findSession(id);
        requireSessionOwner(session, requesterEmail, admin);
        return responses(List.of(session)).getFirst();
    }

    @Transactional(readOnly = true)
    public List<AttendanceSessionResponse> getSessionsByFaculty(
            Long facultyId, String requesterEmail, boolean admin) {
        Faculty faculty = facultyRepository.findById(facultyId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty profile not found"));
        if (!admin && !faculty.getUser().getEmail().equalsIgnoreCase(requesterEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only access your own sessions");
        }
        return responses(sessionRepository.findByFacultySubject_Faculty_IdOrderBySessionDateDescStartTimeDesc(facultyId));
    }

    @Transactional(readOnly = true)
    public List<AttendanceSessionResponse> getSessionsBySubject(
            Long subjectId, String requesterEmail, boolean admin) {
        subjectRepository.findById(subjectId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
        List<AttendanceSession> sessions =
                sessionRepository.findByFacultySubject_Subject_IdOrderBySessionDateDescStartTimeDesc(subjectId);
        if (!admin) {
            Long facultyId = ownFaculty(requesterEmail).getId();
            sessions = sessions.stream().filter(s -> s.getFacultySubject().getFaculty().getId().equals(facultyId)).toList();
        }
        return responses(sessions);
    }

    @Transactional(readOnly = true)
    public List<AttendanceSessionResponse> getSessionsByDate(
            LocalDate date, String requesterEmail, boolean admin) {
        if (date == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session date is required");
        }
        if (admin) return responses(sessionRepository.findBySessionDateOrderByStartTimeAsc(date));
        Long facultyId = ownFaculty(requesterEmail).getId();
        return responses(sessionRepository.findByFacultySubject_Faculty_IdAndSessionDateOrderByStartTimeAsc(
                facultyId, date));
    }

    @Transactional
    public AttendanceSessionResponse closeSession(Long id, String requesterEmail, boolean admin) {
        AttendanceSession session = lockSession(id);
        requireSessionOwner(session, requesterEmail, admin);
        if (session.getFinalizedAt() != null) return responses(List.of(session)).getFirst();
        session.setStatus(AttendanceSessionStatus.CLOSED);
        session.setClosedAt(com.csitos.attendance.util.AttendanceTime.now());
        session.setClosedByEmail(requesterEmail);
        finalizeLocked(session, requesterEmail);
        return save(session);
    }

    @Transactional
    public AttendanceSessionResponse updateSessionStatus(
            Long id, AttendanceSessionStatus status, String requesterEmail, boolean admin) {
        if (status == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session status is required");
        }
        AttendanceSession session = lockSession(id);
        requireSessionOwner(session, requesterEmail, admin);
        if (status == AttendanceSessionStatus.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expired is determined automatically");
        }
        if (!admin && status != AttendanceSessionStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty may close but cannot reopen sessions");
        }
        if (session.getFinalizedAt() != null && status == AttendanceSessionStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A finalized attendance session cannot be reopened");
        }
        boolean expiredOpen = status == AttendanceSessionStatus.OPEN
                && session.getExpiresAt() != null
                && !com.csitos.attendance.util.AttendanceTime.now().isBefore(session.getExpiresAt());
        if (session.getStatus() == status && !expiredOpen
                && !(status == AttendanceSessionStatus.CLOSED && session.getFinalizedAt() == null))
            return responses(List.of(session)).getFirst();
        if (status == AttendanceSessionStatus.CLOSED) {
            session.setClosedAt(com.csitos.attendance.util.AttendanceTime.now());
            session.setClosedByEmail(requesterEmail);
            session.setStatus(status);
            finalizeLocked(session, requesterEmail);
            return save(session);
        } else if (status == AttendanceSessionStatus.OPEN) {
            if (session.getExpiresAt() == null || !com.csitos.attendance.util.AttendanceTime.now().isBefore(session.getExpiresAt())) {
                session.setExpiresAt(com.csitos.attendance.util.AttendanceTime.now().plusMinutes(session.getDurationMinutes()));
            }
        }
        session.setStatus(status);
        return save(session);
    }

    @Transactional
    public AttendanceSessionResponse finalizeSession(Long id, String requesterEmail, boolean admin) {
        AttendanceSession session = lockSession(id);
        requireSessionOwner(session, requesterEmail, admin);
        if (session.getStatus() != AttendanceSessionStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Close the session before finalizing attendance");
        }
        if (session.getFinalizedAt() != null) return responses(List.of(session)).getFirst();
        finalizeLocked(session, requesterEmail);
        return save(session);
    }

    private void finalizeLocked(AttendanceSession session, String requesterEmail) {
        if (session.getFinalizedAt() != null) return;
        Long id = session.getId();
        List<com.csitos.studentSemester.entity.StudentSemester> roster = session.getClassSection() == null
                ? studentSemesterRepository.findBySemesterAndAcademicYearOrderByStudent_EnrollmentNumberAsc(
                        session.getFacultySubject().getSemester(), session.getFacultySubject().getAcademicYear())
                : studentSemesterRepository.findByClassAndAcademicPeriod(session.getClassSection().getId(),
                        session.getFacultySubject().getAcademicYear(), session.getFacultySubject().getSemester());
        roster = roster
                .stream().filter(assignment -> eligibleAtSession(assignment, session)).toList();
        List<AttendanceRecord> existing = recordRepository
                .findByAttendanceSession_IdOrderByStudentSemester_Student_EnrollmentNumberAsc(id);
        java.util.Set<Long> marked = existing.stream().map(record -> record.getStudentSemester().getId())
                .collect(java.util.stream.Collectors.toSet());
        List<AttendanceRecord> absences = roster.stream()
                .filter(assignment -> !marked.contains(assignment.getId()))
                .map(assignment -> {
                    AttendanceRecord record = new AttendanceRecord();
                    record.setAttendanceSession(session);
                    record.setStudentSemester(assignment);
                    record.setStatus(AttendanceStatus.ABSENT);
                    return record;
                }).toList();
        if (!absences.isEmpty()) {
            try {
                recordRepository.saveAllAndFlush(absences);
            } catch (DataIntegrityViolationException exception) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Attendance changed while the session was being finalized. Refresh and try again.");
            }
        }
        session.setFinalizedAt(com.csitos.attendance.util.AttendanceTime.now());
        session.setFinalizedByEmail(requesterEmail);
    }

    @Transactional
    public AttendanceSession findSessionForStudentMarking(String sessionCode) {
        if (sessionCode == null || sessionCode.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the attendance session code");
        }
        AttendanceSession session = sessionRepository.findBySessionCodeForUpdate(sessionCode.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Attendance session code was not found"));
        java.time.LocalDateTime now = com.csitos.attendance.util.AttendanceTime.now();
        if (session.getStatus() != AttendanceSessionStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This attendance session is closed");
        }
        java.time.LocalDateTime startsAt = session.getSessionDate().atTime(session.getStartTime());
        if (now.isBefore(startsAt)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This attendance session has not started yet");
        }
        if (session.getExpiresAt() == null || !now.isBefore(session.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This attendance session code has expired");
        }
        return session;
    }

    public void requireFacultyCanViewSubject(Long subjectId, String requesterEmail, boolean admin) {
        if (admin) return;
        Long facultyId = ownFaculty(requesterEmail).getId();
        boolean assigned = facultySubjectRepository.existsByFaculty_IdAndSubject_Id(facultyId, subjectId);
        if (!assigned) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "You can view attendance reports only for your assigned subjects");
    }

    @Transactional(readOnly = true)
    public long getEligibleStudentCount(Long facultySubjectId, String requesterEmail, boolean admin) {
        return getEligibleStudentCount(facultySubjectId, null, requesterEmail, admin);
    }

    @Transactional(readOnly = true)
    public long getEligibleStudentCount(Long facultySubjectId, Long classSectionId,
                                        String requesterEmail, boolean admin) {
        FacultySubject assignment = facultySubjectRepository.findById(facultySubjectId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty-subject assignment not found"));
        validateFacultySubject(assignment, requesterEmail, admin);
        if (!assignment.getSubject().isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inactive subjects cannot have sessions");
        }
        if (classSectionId == null) return studentSemesterRepository.countBySemesterAndAcademicYearAndStatus(
                assignment.getSemester(), assignment.getAcademicYear(), StudentSemesterStatus.CURRENT);
        ClassSection classSection = classSectionRepository.findById(classSectionId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Class section not found"));
        if (!classSection.isActive() || classSection.getSemester().intValue() != assignment.getSemester()
                || !classSection.getAcademicYear().equals(assignment.getAcademicYear())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class does not match the assignment period");
        }
        return studentSemesterRepository.countByClassAndAcademicPeriod(classSectionId,
                assignment.getAcademicYear(), assignment.getSemester(), StudentSemesterStatus.CURRENT);
    }

    @Transactional(readOnly = true)
    public List<ClassResponse> getSessionClasses(String requesterEmail, boolean admin) {
        List<ClassSection> activeClasses = classSectionRepository.findByActiveTrueOrderByAcademicYearDescClassNameAsc();
        if (admin) {
            return activeClasses.stream().map(c -> new ClassResponse(c, 0L)).toList();
        }
        Faculty faculty = facultyRepository.findByUser_EmailIgnoreCase(requesterEmail).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty profile access denied"));
        List<FacultySubject> assignments = facultySubjectRepository
                .findByFaculty_IdOrderByAcademicYearDescSemesterAsc(faculty.getId());
        if (assignments.isEmpty()) {
            return List.of();
        }
        return activeClasses.stream()
                .filter(c -> assignments.stream().anyMatch(a ->
                        a.getSubject().isActive()
                                && a.getSemester().equals(c.getSemester())
                                && a.getAcademicYear().equals(c.getAcademicYear())))
                .map(c -> new ClassResponse(c, 0L))
                .toList();
    }

    @Transactional
    public AttendanceSession findSessionForRecords(Long id, String requesterEmail, boolean admin, boolean lock) {
        AttendanceSession session = lock ? lockSession(id) : findSession(id);
        requireSessionOwner(session, requesterEmail, admin);
        return session;
    }

    private AttendanceSession lockSession(Long id) {
        return sessionRepository.findByIdForUpdate(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Attendance session not found"));
    }

    private AttendanceSession findSession(Long id) {
        return sessionRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Attendance session not found"));
    }

    private void requireSessionOwner(AttendanceSession session, String email, boolean admin) {
        if (!admin && (email == null || !session.getFacultySubject().getFaculty().getUser()
                .getEmail().equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only access your own sessions");
        }
    }

    private Faculty ownFaculty(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty session access denied");
        }
        return facultyRepository.findByUser_Email(email).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty session access denied"));
    }

    private void validateFacultySubject(FacultySubject assignment, String email, boolean admin) {
        Faculty faculty = assignment.getFaculty();
        if (faculty.getUser() == null || faculty.getUser().getRole() != Role.FACULTY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Faculty-subject assignment is not linked to a FACULTY user");
        }
        if (!admin && (email == null || !faculty.getUser().getEmail().equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can create sessions only for your own subject assignments");
        }
    }

    private void validateRequest(AttendanceSessionRequest request) {
        if (request == null || request.getFacultySubjectId() == null || request.getFacultySubjectId() <= 0
                || request.getSessionDate() == null || request.getSessionNumber() == null
                || request.getSessionNumber() <= 0 || request.getStartTime() == null
                || (request.getDurationMinutes() != null
                && (request.getDurationMinutes() < 5 || request.getDurationMinutes() > 480))
                || request.getEndTime() != null && !request.getStartTime().isBefore(request.getEndTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid attendance session data");
        }
    }

    private void validateSessionDate(String academicYear, LocalDate date) {
        Matcher matcher = ACADEMIC_YEAR.matcher(academicYear == null ? "" : academicYear);
        if (!matcher.matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Faculty-subject academic year must use YYYY-YYYY format");
        }
        int startYear = Integer.parseInt(matcher.group(1));
        int endYear = Integer.parseInt(matcher.group(2));
        if (endYear != startYear + 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Faculty-subject academic year must contain consecutive years");
        }
        int year = date.getYear();
        if (year != startYear && year != endYear) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Session date must fall within the Faculty-subject academic year");
        }
    }

    private AttendanceSessionResponse save(AttendanceSession session) {
        try {
            return responses(List.of(sessionRepository.saveAndFlush(session))).getFirst();
        } catch (DataIntegrityViolationException exception) {
            if (SESSION_CODE_CONSTRAINT.equalsIgnoreCase(violatedConstraint(exception))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "A duplicate attendance code was generated. Please create the session again.");
            }
            if (SESSION_UNIQUE_CONSTRAINT.equalsIgnoreCase(violatedConstraint(exception))) {
                throw duplicateSession();
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Attendance session could not be saved");
        }
    }

    private List<AttendanceSessionResponse> responses(List<AttendanceSession> sessions) {
        if (sessions.isEmpty()) return List.of();
        List<Long> ids = sessions.stream().map(AttendanceSession::getId).toList();
        Map<Long, long[]> statusCounts = new HashMap<>();
        recordRepository.countStatusesBySessionIds(ids,
                        AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, AttendanceStatus.LATE)
                .forEach(count -> statusCounts.put(count.getSessionId(), new long[]{
                        safe(count.getPresentCount()), safe(count.getAbsentCount()), safe(count.getLateCount())}));
        List<AttendanceSessionResponse> result = new ArrayList<>(sessions.size());
        for (AttendanceSession session : sessions) {
            long[] counts = statusCounts.getOrDefault(session.getId(), new long[3]);
            List<com.csitos.studentSemester.entity.StudentSemester> eligible = session.getClassSection() == null
                    ? studentSemesterRepository.findBySemesterAndAcademicYearOrderByStudent_EnrollmentNumberAsc(
                            session.getFacultySubject().getSemester(), session.getFacultySubject().getAcademicYear())
                    : studentSemesterRepository.findByClassAndAcademicPeriod(session.getClassSection().getId(),
                            session.getFacultySubject().getAcademicYear(), session.getFacultySubject().getSemester());
            long expected = eligible
                    .stream().filter(assignment -> eligibleAtSession(assignment, session)).count();
            result.add(new AttendanceSessionResponse(session, expected,
                    counts[0], counts[1], counts[2]));
        }
        return List.copyOf(result);
    }

    private long safe(Long value) { return value == null ? 0L : value; }
    private String periodKey(String year, Integer semester) { return year + "#" + semester; }

    private String generateSessionCode() {
        StringBuilder code = new StringBuilder("CSIT-");
        for (int i = 0; i < 6; i++) code.append(CODE_ALPHABET[SECURE_RANDOM.nextInt(CODE_ALPHABET.length)]);
        return code.toString();
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean eligibleAtSession(com.csitos.studentSemester.entity.StudentSemester assignment,
                                      AttendanceSession session) {
        java.time.LocalDateTime startsAt = session.getSessionDate().atTime(session.getStartTime());
        if (assignment.getEnrollmentDate().isAfter(session.getSessionDate())
                || assignment.getCreatedAt() != null && assignment.getCreatedAt().isAfter(startsAt)) return false;
        return assignment.getStatus() == StudentSemesterStatus.CURRENT
                || assignment.getUpdatedAt() != null && assignment.getUpdatedAt().isAfter(startsAt);
    }

    private String violatedConstraint(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())) return violation.getConstraintName();
        }
        return null;
    }

    private ResponseStatusException duplicateSession() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "A session with this number already exists for the assignment and date");
    }

}

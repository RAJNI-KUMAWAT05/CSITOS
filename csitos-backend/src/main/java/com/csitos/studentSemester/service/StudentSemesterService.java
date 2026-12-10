package com.csitos.studentSemester.service;

import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.studentSemester.dto.StudentSemesterRequest;
import com.csitos.studentSemester.dto.StudentSemesterResponse;
import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.user.entity.Role;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentSemesterService {
    private static final String HISTORY_CONSTRAINT = "uk_student_semester_history";
    private static final String CURRENT_ASSIGNMENT_CONSTRAINT = "uq_student_semesters_one_current_per_student";
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");

    private final StudentSemesterRepository assignmentRepository;
    private final StudentRepository studentRepository;

    public StudentSemesterService(StudentSemesterRepository assignmentRepository,
                                  StudentRepository studentRepository) {
        this.assignmentRepository = assignmentRepository;
        this.studentRepository = studentRepository;
    }

    @Transactional
    public StudentSemesterResponse assignStudentToSemester(StudentSemesterRequest request) {
        validateRequest(request);
        String year = normalizeAcademicYear(request.getAcademicYear());
        Student student = lockStudent(request.getStudentId());
        validateStudentAccount(student);
        if (assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(
                student.getId(), year, request.getSemester())) {
            throw duplicateAssignment();
        }
        if (assignmentRepository.findByStudent_IdAndStatus(student.getId(), StudentSemesterStatus.CURRENT).isPresent()) {
            throw currentConflict();
        }
        StudentSemester assignment = new StudentSemester();
        assignment.setStudent(student);
        assignment.setAcademicYear(year);
        assignment.setSemester(request.getSemester());
        assignment.setEnrollmentDate(request.getEnrollmentDate());
        assignment.setStatus(StudentSemesterStatus.CURRENT);
        return save(assignment);
    }

    @Transactional(readOnly = true)
    public List<StudentSemesterResponse> getAllAssignments() {
        return responses(assignmentRepository.findAll());
    }

    @Transactional(readOnly = true)
    public StudentSemesterResponse getAssignmentById(Long id, String requesterEmail, boolean admin) {
        StudentSemester assignment = findAssignment(id);
        requireOwner(assignment.getStudent(), requesterEmail, admin);
        return new StudentSemesterResponse(assignment);
    }

    @Transactional(readOnly = true)
    public List<StudentSemesterResponse> getAssignmentsByStudent(
            Long studentId, String requesterEmail, boolean admin) {
        Student student = findStudent(studentId);
        requireOwner(student, requesterEmail, admin);
        return responses(assignmentRepository.findByStudent_IdOrderByAcademicYearDescSemesterAsc(studentId));
    }

    @Transactional(readOnly = true)
    public List<StudentSemesterResponse> getAssignmentsByAcademicYear(
            String academicYear, String requesterEmail, boolean admin) {
        String year = normalizeAcademicYear(academicYear);
        if (admin) {
            return responses(assignmentRepository.findByAcademicYearOrderBySemesterAsc(year));
        }
        Long studentId = ownStudent(requesterEmail).getId();
        return responses(assignmentRepository.findByStudent_IdAndAcademicYearOrderBySemesterAsc(studentId, year));
    }

    @Transactional(readOnly = true)
    public List<StudentSemesterResponse> getAssignmentsBySemester(
            Integer semester, String requesterEmail, boolean admin) {
        validateSemester(semester);
        if (admin) {
            return responses(assignmentRepository.findBySemesterOrderByAcademicYearDesc(semester));
        }
        Long studentId = ownStudent(requesterEmail).getId();
        return responses(assignmentRepository.findByStudent_IdOrderByAcademicYearDescSemesterAsc(studentId)
                .stream().filter(assignment -> assignment.getSemester().equals(semester)).toList());
    }

    @Transactional(readOnly = true)
    public StudentSemesterResponse getCurrentAssignmentByStudent(
            Long studentId, String requesterEmail, boolean admin) {
        Student student = findStudent(studentId);
        requireOwner(student, requesterEmail, admin);
        StudentSemester assignment = assignmentRepository.findByStudent_IdAndStatus(
                studentId, StudentSemesterStatus.CURRENT).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Current semester assignment not found"));
        return new StudentSemesterResponse(assignment);
    }

    @Transactional
    public StudentSemesterResponse updateAssignmentStatus(Long id, StudentSemesterStatus status) {
        if (status == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assignment status is required");
        }
        Long studentId = assignmentRepository.findStudentIdByAssignmentId(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student-semester assignment not found"));
        lockStudent(studentId);
        StudentSemester assignment = findAssignment(id);
        if (assignment.getStatus() == status) {
            return new StudentSemesterResponse(assignment);
        }
        if (assignment.getStatus() != StudentSemesterStatus.CURRENT
                || status == StudentSemesterStatus.CURRENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only CURRENT assignments can transition to COMPLETED or WITHDRAWN");
        }
        assignment.setStatus(status);
        return save(assignment);
    }

    @Transactional
    public StudentSemesterResponse promoteStudentToNextSemester(Long studentId, String requestedAcademicYear) {
        Student student = lockStudent(studentId);
        validateStudentAccount(student);
        StudentSemester current = assignmentRepository.findByStudent_IdAndStatus(
                studentId, StudentSemesterStatus.CURRENT).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Current semester assignment not found"));
        if (current.getSemester() >= 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A student in semester 8 cannot be promoted to another semester");
        }
        String year = requestedAcademicYear == null || requestedAcademicYear.isBlank()
                ? current.getAcademicYear() : normalizeAcademicYear(requestedAcademicYear);
        int nextSemester = current.getSemester() + 1;
        if (assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(studentId, year, nextSemester)) {
            throw duplicateAssignment();
        }

        current.setStatus(StudentSemesterStatus.COMPLETED);
        save(current);

        StudentSemester next = new StudentSemester();
        next.setStudent(student);
        next.setAcademicYear(year);
        next.setSemester(nextSemester);
        next.setEnrollmentDate(LocalDate.now());
        next.setStatus(StudentSemesterStatus.CURRENT);
        return save(next);
    }

    @Transactional
    public void deleteAssignment(Long id) {
        Long studentId = assignmentRepository.findStudentIdByAssignmentId(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student-semester assignment not found"));
        lockStudent(studentId);
        StudentSemester assignment = findAssignment(id);
        assignmentRepository.delete(assignment);
        assignmentRepository.flush();
    }

    private Student lockStudent(Long studentId) {
        Student student = studentRepository.findByIdForUpdate(studentId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        validateStudentAccount(student);
        return student;
    }

    private void validateStudentAccount(Student student) {
        if (student.getUser() == null || student.getUser().getId() == null
                || student.getUser().getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Student must be linked to an existing STUDENT user account");
        }
    }

    private Student findStudent(Long id) {
        Student student = studentRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        validateStudentAccount(student);
        return student;
    }

    private Student ownStudent(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student assignment access denied");
        }
        return studentRepository.findByUser_Email(email).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Student assignment access denied"));
    }

    private void requireOwner(Student student, String requesterEmail, boolean admin) {
        if (!admin && (requesterEmail == null || student.getUser() == null
                || !student.getUser().getEmail().equalsIgnoreCase(requesterEmail))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only access your own assignments");
        }
    }

    private StudentSemester findAssignment(Long id) {
        return assignmentRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student-semester assignment not found"));
    }

    private StudentSemesterResponse save(StudentSemester assignment) {
        try {
            return new StudentSemesterResponse(assignmentRepository.saveAndFlush(assignment));
        } catch (DataIntegrityViolationException exception) {
            String constraint = violatedConstraint(exception);
            if (HISTORY_CONSTRAINT.equalsIgnoreCase(constraint)) {
                throw duplicateAssignment();
            }
            if (CURRENT_ASSIGNMENT_CONSTRAINT.equalsIgnoreCase(constraint)) {
                throw currentConflict();
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Student-semester assignment could not be saved");
        }
    }

    private String violatedConstraint(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())) {
                return violation.getConstraintName();
            }
        }
        return null;
    }

    private List<StudentSemesterResponse> responses(List<StudentSemester> assignments) {
        return assignments.stream().map(StudentSemesterResponse::new).toList();
    }

    private void validateRequest(StudentSemesterRequest request) {
        if (request == null || request.getStudentId() == null || request.getStudentId() <= 0
                || request.getEnrollmentDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid student-semester assignment data");
        }
        validateSemester(request.getSemester());
        normalizeAcademicYear(request.getAcademicYear());
    }

    private void validateSemester(Integer semester) {
        if (semester == null || semester < 1 || semester > 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Semester must be between 1 and 8");
        }
    }

    private String normalizeAcademicYear(String year) {
        if (year == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Academic year must use YYYY-YYYY format");
        }
        String normalized = year.trim().toUpperCase(Locale.ROOT);
        Matcher matcher = ACADEMIC_YEAR.matcher(normalized);
        if (!matcher.matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Academic year must use YYYY-YYYY format");
        }
        int start = Integer.parseInt(matcher.group(1));
        int end = Integer.parseInt(matcher.group(2));
        if (end != start + 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Academic year must contain consecutive years");
        }
        return normalized;
    }

    private ResponseStatusException duplicateAssignment() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "This student already has an assignment for that academic year and semester");
    }

    private ResponseStatusException currentConflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "The student already has a CURRENT semester assignment");
    }
}

package com.csitos.facultySubject.service;

import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.dto.FacultySubjectRequest;
import com.csitos.facultySubject.dto.FacultySubjectResponse;
import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.repository.SubjectRepository;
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
public class FacultySubjectService {
    private static final String ASSIGNMENT_CONSTRAINT = "uk_faculty_subject_year_semester";
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");

    private final FacultySubjectRepository assignmentRepository;
    private final FacultyRepository facultyRepository;
    private final SubjectRepository subjectRepository;

    public FacultySubjectService(FacultySubjectRepository assignmentRepository,
                                 FacultyRepository facultyRepository,
                                 SubjectRepository subjectRepository) {
        this.assignmentRepository = assignmentRepository;
        this.facultyRepository = facultyRepository;
        this.subjectRepository = subjectRepository;
    }

    @Transactional
    public FacultySubjectResponse assignSubject(FacultySubjectRequest request) {
        validateRequest(request);
        String academicYear = normalizeAcademicYear(request.getAcademicYear());
        Faculty faculty = facultyRepository.findById(request.getFacultyId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty profile not found"));
        Subject subject = subjectRepository.findById(request.getSubjectId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
        if (!subject.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inactive subjects cannot be assigned");
        }
        if (!request.getSemester().equals(subject.getSemester())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Assignment semester must match the subject semester");
        }
        if (assignmentRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                faculty.getId(), subject.getId(), academicYear, request.getSemester())) {
            throw duplicateAssignment();
        }

        FacultySubject assignment = new FacultySubject();
        assignment.setFaculty(faculty);
        assignment.setSubject(subject);
        assignment.setAcademicYear(academicYear);
        assignment.setSemester(request.getSemester());
        try {
            return new FacultySubjectResponse(assignmentRepository.saveAndFlush(assignment));
        } catch (DataIntegrityViolationException exception) {
            if (ASSIGNMENT_CONSTRAINT.equalsIgnoreCase(violatedConstraint(exception))) {
                throw duplicateAssignment();
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Assignment could not be saved");
        }
    }

    @Transactional(readOnly = true)
    public List<FacultySubjectResponse> getAllAssignments() {
        return responses(assignmentRepository.findAllByOrderByAcademicYearDescSemesterAsc());
    }

    @Transactional(readOnly = true)
    public List<FacultySubjectResponse> getMyAssignments(String requesterEmail) {
        Long facultyId = ownFaculty(requesterEmail).getId();
        return responses(assignmentRepository.findByFaculty_IdOrderByAcademicYearDescSemesterAsc(facultyId));
    }

    @Transactional(readOnly = true)
    public FacultySubjectResponse getAssignmentById(Long id, String requesterEmail, boolean admin) {
        FacultySubject assignment = findAssignment(id);
        requireOwner(assignment.getFaculty(), requesterEmail, admin);
        return new FacultySubjectResponse(assignment);
    }

    @Transactional(readOnly = true)
    public List<FacultySubjectResponse> getAssignmentsByFaculty(
            Long facultyId, String requesterEmail, boolean admin) {
        Faculty faculty = findFaculty(facultyId);
        requireOwner(faculty, requesterEmail, admin);
        return responses(assignmentRepository.findByFaculty_IdOrderByAcademicYearDescSemesterAsc(facultyId));
    }

    @Transactional(readOnly = true)
    public List<FacultySubjectResponse> getAssignmentsBySubject(
            Long subjectId, String requesterEmail, boolean admin) {
        findSubject(subjectId);
        List<FacultySubject> assignments = assignmentRepository.findBySubject_IdOrderByAcademicYearDescSemesterAsc(subjectId);
        if (!admin) {
            Long ownFacultyId = ownFaculty(requesterEmail).getId();
            assignments = assignments.stream().filter(a -> a.getFaculty().getId().equals(ownFacultyId)).toList();
        }
        return responses(assignments);
    }

    @Transactional(readOnly = true)
    public List<FacultySubjectResponse> getAssignmentsByAcademicYear(
            String year, String requesterEmail, boolean admin) {
        String academicYear = normalizeAcademicYear(year);
        if (admin) {
            return responses(assignmentRepository.findByAcademicYearOrderBySemesterAsc(academicYear));
        }
        Long ownFacultyId = ownFaculty(requesterEmail).getId();
        return responses(assignmentRepository.findByFaculty_IdAndAcademicYearOrderBySemesterAsc(
                ownFacultyId, academicYear));
    }

    @Transactional(readOnly = true)
    public List<FacultySubjectResponse> getFacultyAssignmentsByAcademicYear(
            Long facultyId, String year, String requesterEmail, boolean admin) {
        Faculty faculty = findFaculty(facultyId);
        requireOwner(faculty, requesterEmail, admin);
        String academicYear = normalizeAcademicYear(year);
        return responses(assignmentRepository.findByFaculty_IdAndAcademicYearOrderBySemesterAsc(
                facultyId, academicYear));
    }

    @Transactional
    public void deleteAssignment(Long id) {
        assignmentRepository.delete(findAssignment(id));
    }

    private FacultySubject findAssignment(Long id) {
        return assignmentRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty-subject assignment not found"));
    }

    private Faculty findFaculty(Long id) {
        return facultyRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty profile not found"));
    }

    private Subject findSubject(Long id) {
        return subjectRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
    }

    private Faculty ownFaculty(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty profile access denied");
        }
        return facultyRepository.findByUser_Email(email).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty profile access denied"));
    }

    private void requireOwner(Faculty faculty, String requesterEmail, boolean admin) {
        if (!admin && (requesterEmail == null
                || !faculty.getUser().getEmail().equalsIgnoreCase(requesterEmail))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only access your own assignments");
        }
    }

    private void validateRequest(FacultySubjectRequest request) {
        if (request == null || request.getFacultyId() == null || request.getFacultyId() <= 0
                || request.getSubjectId() == null || request.getSubjectId() <= 0
                || request.getSemester() == null || request.getSemester() < 1 || request.getSemester() > 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid faculty-subject assignment data");
        }
        normalizeAcademicYear(request.getAcademicYear());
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

    private List<FacultySubjectResponse> responses(List<FacultySubject> assignments) {
        return assignments.stream().map(FacultySubjectResponse::new).toList();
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

    private ResponseStatusException duplicateAssignment() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "This subject is already assigned to this faculty member for that academic year and semester");
    }
}

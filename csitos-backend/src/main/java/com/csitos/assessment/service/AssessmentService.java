package com.csitos.assessment.service;

import com.csitos.assessment.dto.AssessmentRequest;
import com.csitos.assessment.dto.AssessmentResponse;
import com.csitos.assessment.dto.EligibleStudentResponse;
import com.csitos.assessment.entity.Assessment;
import com.csitos.assessment.repository.AssessmentRepository;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.repository.ClassSectionRepository;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.repository.SubjectRepository;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AssessmentService {
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");

    private final AssessmentRepository assessmentRepository;
    private final ClassSectionRepository classRepository;
    private final SubjectRepository subjectRepository;
    private final FacultyRepository facultyRepository;
    private final FacultySubjectRepository facultySubjectRepository;
    private final StudentClassAssignmentRepository studentAssignmentRepository;

    public AssessmentService(AssessmentRepository assessmentRepository,
                             ClassSectionRepository classRepository,
                             SubjectRepository subjectRepository,
                             FacultyRepository facultyRepository,
                             FacultySubjectRepository facultySubjectRepository,
                             StudentClassAssignmentRepository studentAssignmentRepository) {
        this.assessmentRepository = assessmentRepository;
        this.classRepository = classRepository;
        this.subjectRepository = subjectRepository;
        this.facultyRepository = facultyRepository;
        this.facultySubjectRepository = facultySubjectRepository;
        this.studentAssignmentRepository = studentAssignmentRepository;
    }

    @Transactional
    public AssessmentResponse create(AssessmentRequest request, String requesterEmail, boolean admin) {
        String year = normalizeAcademicYear(request.academicYear());
        ClassSection classSection = classRepository.findById(request.classId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Class not found"));
        Subject subject = subjectRepository.findById(request.subjectId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));

        Faculty faculty;
        if (admin) {
            if (request.facultyId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Faculty ID is required for admin-created assessments");
            }
            faculty = facultyRepository.findById(request.facultyId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty profile not found"));
        } else {
            faculty = ownFaculty(requesterEmail);
            if (request.facultyId() != null && !request.facultyId().equals(faculty.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can create assessments only for your own faculty profile");
            }
        }

        validateFacultyAssignment(faculty, subject, classSection, year, request.semester());
        if (!classSection.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inactive classes cannot have assessments");
        }
        if (!subject.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inactive subjects cannot be used for assessments");
        }
        if (assessmentRepository.existsByClassSection_IdAndSubject_IdAndAcademicYearAndSemesterAndAssessmentNameIgnoreCase(
                classSection.getId(), subject.getId(), year, request.semester(), request.assessmentName().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An assessment with this name already exists for this class, subject and period");
        }

        Assessment assessment = new Assessment();
        assessment.setAssessmentType(request.assessmentType() == null
                ? legacyType(request.assessmentName()) : request.assessmentType());
        assessment.setAssessmentName(request.assessmentName().trim());
        assessment.setDescription(request.description() == null ? null : request.description().trim());
        assessment.setAssessmentDate(request.assessmentDate());
        assessment.setAcademicYear(year);
        assessment.setSemester(request.semester());
        assessment.setMaximumMarks(request.maximumMarks());
        assessment.setClassSection(classSection);
        assessment.setSubject(subject);
        assessment.setFaculty(faculty);
        assessment.setPublished(false);
        return new AssessmentResponse(assessmentRepository.saveAndFlush(assessment));
    }

    @Transactional(readOnly = true)
    public List<AssessmentResponse> list(String requesterEmail, boolean admin) {
        List<Assessment> assessments = admin
                ? assessmentRepository.findAllByOrderByAcademicYearDescSemesterAscIdAsc()
                : assessmentRepository.findByFaculty_IdOrderByAcademicYearDescSemesterAscIdAsc(ownFaculty(requesterEmail).getId());
        return assessments.stream().map(AssessmentResponse::new).toList();
    }

    @Transactional(readOnly = true)
    public List<EligibleStudentResponse> eligibleStudents(Long assessmentId, String requesterEmail, boolean admin) {
        Assessment assessment = assessmentRepository.findById(assessmentId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        requireAssessmentAccess(assessment, requesterEmail, admin);
        return studentAssignmentRepository
                .findByClassSection_IdAndAcademicYearAndActiveTrueOrderByStudent_EnrollmentNumberAsc(
                        assessment.getClassSection().getId(), assessment.getAcademicYear())
                .stream().map(EligibleStudentResponse::new).toList();
    }

    private void requireAssessmentAccess(Assessment assessment, String email, boolean admin) {
        if (!admin && !assessment.getFaculty().getUser().getEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can access only your own assessments");
        }
    }

    private Faculty ownFaculty(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty profile access denied");
        }
        return facultyRepository.findByUser_Email(email).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty profile access denied"));
    }

    private void validateFacultyAssignment(Faculty faculty, Subject subject, ClassSection classSection,
                                           String year, Integer semester) {
        if (!year.equals(classSection.getAcademicYear()) || !semester.equals(classSection.getSemester())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment period must match the selected class");
        }
        if (!semester.equals(subject.getSemester())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment semester must match the subject semester");
        }
        if (classSection.getFacultyInCharge() == null
                || !classSection.getFacultyInCharge().getId().equals(faculty.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Faculty must be in charge of the selected class");
        }
        if (!facultySubjectRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                faculty.getId(), subject.getId(), year, semester)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Subject is not assigned to this faculty member for the selected academic period");
        }
    }

    private String normalizeAcademicYear(String year) {
        if (year == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Academic year must use YYYY-YYYY format");
        }
        String normalized = year.trim().toUpperCase(Locale.ROOT);
        var matcher = ACADEMIC_YEAR.matcher(normalized);
        if (!matcher.matches() || Integer.parseInt(matcher.group(2)) != Integer.parseInt(matcher.group(1)) + 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Academic year must use consecutive YYYY-YYYY years");
        }
        return normalized;
    }

    private com.csitos.assessment.entity.AssessmentType legacyType(String name) {
        return switch (name.trim().toUpperCase(Locale.ROOT).replace(' ', '_')) {
            case "MST_1" -> com.csitos.assessment.entity.AssessmentType.MST_1;
            case "MST_2" -> com.csitos.assessment.entity.AssessmentType.MST_2;
            case "MST_3" -> com.csitos.assessment.entity.AssessmentType.MST_3;
            case "INTERNAL_MARKS" -> com.csitos.assessment.entity.AssessmentType.INTERNAL_MARKS;
            default -> com.csitos.assessment.entity.AssessmentType.INTERNAL_ASSESSMENT;
        };
    }
}

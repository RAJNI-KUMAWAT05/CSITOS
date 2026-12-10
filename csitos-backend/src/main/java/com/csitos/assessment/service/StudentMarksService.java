package com.csitos.assessment.service;

import com.csitos.assessment.dto.AssessmentMarksResponse;
import com.csitos.assessment.dto.BulkStudentMarksRequest;
import com.csitos.assessment.dto.EligibleStudentResponse;
import com.csitos.assessment.dto.PublishedStudentMarkResponse;
import com.csitos.assessment.dto.StudentInternalMarksResponse;
import com.csitos.assessment.dto.StudentMarkEntryRequest;
import com.csitos.assessment.dto.StudentMarkResponse;
import com.csitos.assessment.dto.StudentMarkRowResponse;
import com.csitos.assessment.entity.Assessment;
import com.csitos.assessment.entity.StudentMarks;
import com.csitos.assessment.repository.AssessmentRepository;
import com.csitos.assessment.repository.StudentMarksRepository;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.csitos.assessment.service.AssessmentService;

@Service
public class StudentMarksService {
    private final AssessmentRepository assessmentRepository;
    private final StudentMarksRepository marksRepository;
    private final StudentClassAssignmentRepository studentAssignmentRepository;
    private final AssessmentService assessmentService;

    public StudentMarksService(AssessmentRepository assessmentRepository,
                               StudentMarksRepository marksRepository,
                               StudentClassAssignmentRepository studentAssignmentRepository,
                               AssessmentService assessmentService) {
        this.assessmentRepository = assessmentRepository;
        this.marksRepository = marksRepository;
        this.studentAssignmentRepository = studentAssignmentRepository;
        this.assessmentService = assessmentService;
    }

    @Transactional(readOnly = true)
    public AssessmentMarksResponse getFacultyMarks(Long assessmentId, String email) {
        Assessment assessment = requireAssessmentAccess(assessmentId, email, false);
        Map<Long, StudentMarks> saved = new HashMap<>();
        marksRepository.findByAssessment_Id(assessmentId).forEach(mark -> saved.put(mark.getStudent().getId(), mark));
        List<StudentMarkRowResponse> rows = assessmentService.eligibleStudents(assessmentId, email, false).stream()
                .map(student -> row(student, saved.get(student.studentId())))
                .toList();
        return new AssessmentMarksResponse(assessment, rows);
    }

    @Transactional
    public List<StudentMarkResponse> saveMarks(Long assessmentId, BulkStudentMarksRequest request, String email) {
        Assessment assessment = lockAssessment(assessmentId);
        requireAssessmentOwner(assessment, email);
        if (assessment.isPublished()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hide published marks before editing them");
        }

        List<EligibleStudentResponse> roster = assessmentService.eligibleStudents(assessmentId, email, false);
        Set<Long> eligibleStudentIds = new HashSet<>();
        roster.forEach(student -> eligibleStudentIds.add(student.studentId()));
        Set<Long> submittedIds = new HashSet<>();
        for (StudentMarkEntryRequest entry : request.marks()) {
            if (!submittedIds.add(entry.studentId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A student may appear only once in a marks submission");
            }
            if (!eligibleStudentIds.contains(entry.studentId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A submitted student is not actively assigned to this assessment class and academic year");
            }
            if (entry.obtainedMarks().compareTo(assessment.getMaximumMarks()) > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Obtained marks cannot exceed the assessment maximum of " + assessment.getMaximumMarks());
            }
        }

        List<StudentMarks> entities = new ArrayList<>();
        for (StudentMarkEntryRequest entry : request.marks()) {
            StudentMarks marks = marksRepository.findByAssessment_IdAndStudent_Id(assessmentId, entry.studentId())
                    .orElseGet(StudentMarks::new);
            if (marks.getId() == null) {
                marks.setAssessment(assessment);
                marks.setStudent(studentAssignmentRepository
                        .findByStudent_IdAndClassSection_IdAndAcademicYearAndActiveTrue(entry.studentId(),
                                assessment.getClassSection().getId(), assessment.getAcademicYear())
                        .map(com.csitos.classroom.entity.StudentClassAssignment::getStudent)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "Student is no longer assigned to this class")));
            }
            marks.setObtainedMarks(entry.obtainedMarks());
            marks.setRemarks(entry.remarks() == null || entry.remarks().isBlank() ? null : entry.remarks().trim());
            entities.add(marks);
        }
        return marksRepository.saveAllAndFlush(entities).stream().map(StudentMarkResponse::new).toList();
    }

    @Transactional
    public boolean setPublished(Long assessmentId, boolean published, String email) {
        Assessment assessment = lockAssessment(assessmentId);
        requireAssessmentOwner(assessment, email);
        assessment.setPublished(published);
        assessmentRepository.saveAndFlush(assessment);
        return assessment.isPublished();
    }

    @Transactional(readOnly = true)
    public StudentInternalMarksResponse getMyPublishedMarks(String authenticatedEmail) {
        List<PublishedStudentMarkResponse> published = marksRepository
                .findByStudent_User_EmailIgnoreCaseAndAssessment_PublishedTrue(authenticatedEmail)
                .stream().map(mark -> {
                    Assessment assessment = mark.getAssessment();
                    BigDecimal percent = mark.getObtainedMarks().multiply(BigDecimal.valueOf(100))
                            .divide(assessment.getMaximumMarks(), 2, RoundingMode.HALF_UP);
                    return new PublishedStudentMarkResponse(assessment.getId(), assessment.getAssessmentName(),
                            assessment.getAssessmentType(), assessment.getAcademicYear(), assessment.getSemester(),
                            assessment.getClassSection().getClassName(), assessment.getSubject().getId(),
                            assessment.getSubject().getSubjectCode(), assessment.getSubject().getSubjectName(),
                            mark.getObtainedMarks(), assessment.getMaximumMarks(), percent, mark.getUpdatedAt());
                }).toList();
        return new StudentInternalMarksResponse(!published.isEmpty(), published);
    }

    @Transactional(readOnly = true)
    public Assessment assessmentForReport(Long assessmentId, String email) {
        return requireAssessmentAccess(assessmentId, email, false);
    }

    private Assessment requireAssessmentAccess(Long id, String email, boolean admin) {
        Assessment assessment = assessmentRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (!admin) requireAssessmentOwner(assessment, email);
        return assessment;
    }

    private Assessment lockAssessment(Long id) {
        return assessmentRepository.findByIdForUpdate(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
    }

    private void requireAssessmentOwner(Assessment assessment, String email) {
        if (email == null || !assessment.getFaculty().getUser().getEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can manage only your own assessments");
        }
    }

    private StudentMarkRowResponse row(EligibleStudentResponse student, StudentMarks marks) {
        return new StudentMarkRowResponse(student.studentId(), student.enrollmentNumber(), student.fullName(),
                marks == null ? null : marks.getId(), marks == null ? null : marks.getObtainedMarks(),
                marks == null ? null : marks.getRemarks());
    }
}

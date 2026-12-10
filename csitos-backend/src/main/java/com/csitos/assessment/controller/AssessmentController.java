package com.csitos.assessment.controller;

import com.csitos.assessment.dto.AssessmentRequest;
import com.csitos.assessment.dto.AssessmentResponse;
import com.csitos.assessment.dto.AssessmentMarksResponse;
import com.csitos.assessment.dto.AssessmentReportResponse;
import com.csitos.assessment.entity.AssessmentType;
import com.csitos.assessment.dto.BulkStudentMarksRequest;
import com.csitos.assessment.dto.EligibleStudentResponse;
import com.csitos.assessment.dto.PublicationRequest;
import com.csitos.assessment.dto.StudentMarkResponse;
import com.csitos.assessment.service.AssessmentService;
import com.csitos.assessment.service.AssessmentReportService;
import com.csitos.assessment.service.StudentMarksService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.math.BigDecimal;

@RestController
@Validated
@RequestMapping("/api/assessments")
public class AssessmentController {
    private final AssessmentService assessmentService;
    private final StudentMarksService marksService;
    private final AssessmentReportService reportService;

    public AssessmentController(AssessmentService assessmentService, StudentMarksService marksService,
                                AssessmentReportService reportService) {
        this.assessmentService = assessmentService;
        this.marksService = marksService;
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<AssessmentResponse> create(@Valid @RequestBody AssessmentRequest request,
                                                     Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assessmentService.create(
                request, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping
    public ResponseEntity<List<AssessmentResponse>> list(Authentication authentication) {
        return ResponseEntity.ok(assessmentService.list(authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/{id}/students")
    public ResponseEntity<List<EligibleStudentResponse>> eligibleStudents(@PathVariable Long id,
                                                                           Authentication authentication) {
        return ResponseEntity.ok(assessmentService.eligibleStudents(
                id, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/{id}/marks")
    public ResponseEntity<AssessmentMarksResponse> getMarks(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(marksService.getFacultyMarks(id, authentication.getName()));
    }

    @PostMapping("/{id}/marks")
    public ResponseEntity<List<StudentMarkResponse>> saveMarks(@PathVariable Long id,
            @Valid @RequestBody BulkStudentMarksRequest request, Authentication authentication) {
        return ResponseEntity.ok(marksService.saveMarks(id, request, authentication.getName()));
    }

    @PatchMapping("/{id}/publication")
    public ResponseEntity<AssessmentResponse> setPublication(@PathVariable Long id,
            @Valid @RequestBody PublicationRequest request, Authentication authentication) {
        marksService.setPublished(id, request.published(), authentication.getName());
        return ResponseEntity.ok(assessmentService.list(authentication.getName(), false).stream()
                .filter(assessment -> assessment.id().equals(id)).findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Assessment not found")));
    }

    @GetMapping("/reports")
    public ResponseEntity<AssessmentReportResponse> reports(Authentication authentication,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String academicYear,
            @RequestParam(required = false) @Min(1) @Max(8) Integer semester,
            @RequestParam(required = false) AssessmentType assessmentType,
            @RequestParam(required = false) @DecimalMin("0.0") BigDecimal minimumMarks,
            @RequestParam(required = false) @DecimalMin("0.0") BigDecimal maximumMarks,
            @RequestParam(required = false) @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal minimumPercent,
            @RequestParam(required = false) @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal maximumPercent,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "desc") String direction,
            @RequestParam(required = false) @DecimalMin("0.0") BigDecimal aboveThreshold,
            @RequestParam(required = false) @DecimalMin("0.0") BigDecimal belowThreshold,
            @RequestParam(required = false) @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal abovePercent,
            @RequestParam(required = false) @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal belowPercent,
            @RequestParam(defaultValue = "5") @Min(1) @Max(100) Integer topCount) {
        return ResponseEntity.ok(reportService.report(authentication.getName(), classId, subjectId, academicYear,
                semester, assessmentType, minimumMarks, maximumMarks, minimumPercent, maximumPercent,
                search, direction, aboveThreshold, belowThreshold, abovePercent, belowPercent, topCount));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }
}

package com.csitos.studentSemester.controller;

import com.csitos.studentSemester.dto.StudentSemesterPromotionRequest;
import com.csitos.studentSemester.dto.StudentSemesterRequest;
import com.csitos.studentSemester.dto.StudentSemesterResponse;
import com.csitos.studentSemester.dto.StudentSemesterStatusRequest;
import com.csitos.studentSemester.service.StudentSemesterService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/student-semesters")
public class StudentSemesterController {
    private final StudentSemesterService assignmentService;

    public StudentSemesterController(StudentSemesterService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping
    public ResponseEntity<StudentSemesterResponse> assignStudent(
            @Valid @RequestBody StudentSemesterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assignmentService.assignStudentToSemester(request));
    }

    @GetMapping
    public ResponseEntity<List<StudentSemesterResponse>> getAllAssignments() {
        return ResponseEntity.ok(assignmentService.getAllAssignments());
    }

    @GetMapping("/{id}")
    public ResponseEntity<StudentSemesterResponse> getAssignmentById(
            @PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentById(
                id, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/student/{studentId}")
    public ResponseEntity<List<StudentSemesterResponse>> getAssignmentsByStudent(
            @PathVariable Long studentId, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentsByStudent(
                studentId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/academic-year/{academicYear}")
    public ResponseEntity<List<StudentSemesterResponse>> getAssignmentsByAcademicYear(
            @PathVariable String academicYear, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentsByAcademicYear(
                academicYear, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/semester/{semester}")
    public ResponseEntity<List<StudentSemesterResponse>> getAssignmentsBySemester(
            @PathVariable @Min(1) @Max(8) Integer semester, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentsBySemester(
                semester, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/student/{studentId}/current")
    public ResponseEntity<StudentSemesterResponse> getCurrentAssignment(
            @PathVariable Long studentId, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getCurrentAssignmentByStudent(
                studentId, authentication.getName(), isAdmin(authentication)));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<StudentSemesterResponse> updateStatus(
            @PathVariable Long id, @Valid @RequestBody StudentSemesterStatusRequest request) {
        return ResponseEntity.ok(assignmentService.updateAssignmentStatus(id, request.getStatus()));
    }

    @PostMapping("/student/{studentId}/promote")
    public ResponseEntity<StudentSemesterResponse> promote(
            @PathVariable Long studentId,
            @Valid @RequestBody(required = false) StudentSemesterPromotionRequest request) {
        String academicYear = request == null ? null : request.getAcademicYear();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assignmentService.promoteStudentToNextSemester(studentId, academicYear));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAssignment(@PathVariable Long id) {
        assignmentService.deleteAssignment(id);
        return ResponseEntity.noContent().build();
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }
}

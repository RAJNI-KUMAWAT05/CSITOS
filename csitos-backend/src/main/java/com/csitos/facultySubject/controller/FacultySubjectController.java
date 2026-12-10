package com.csitos.facultySubject.controller;

import com.csitos.facultySubject.dto.FacultySubjectRequest;
import com.csitos.facultySubject.dto.FacultySubjectResponse;
import com.csitos.facultySubject.service.FacultySubjectService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/faculty-subjects")
public class FacultySubjectController {
    private final FacultySubjectService assignmentService;

    public FacultySubjectController(FacultySubjectService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping
    public ResponseEntity<FacultySubjectResponse> assignSubject(
            @Valid @RequestBody FacultySubjectRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assignmentService.assignSubject(request));
    }

    @GetMapping
    public ResponseEntity<List<FacultySubjectResponse>> getAllAssignments() {
        return ResponseEntity.ok(assignmentService.getAllAssignments());
    }

    @GetMapping("/me")
    public ResponseEntity<List<FacultySubjectResponse>> getMyAssignments(Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getMyAssignments(authentication.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<FacultySubjectResponse> getAssignmentById(
            @PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentById(
                id, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/faculty/{facultyId}")
    public ResponseEntity<List<FacultySubjectResponse>> getAssignmentsByFaculty(
            @PathVariable Long facultyId, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentsByFaculty(
                facultyId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/subject/{subjectId}")
    public ResponseEntity<List<FacultySubjectResponse>> getAssignmentsBySubject(
            @PathVariable Long subjectId, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentsBySubject(
                subjectId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/academic-year/{academicYear}")
    public ResponseEntity<List<FacultySubjectResponse>> getAssignmentsByAcademicYear(
            @PathVariable String academicYear, Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getAssignmentsByAcademicYear(
                academicYear, authentication.getName(), isAdmin(authentication)));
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

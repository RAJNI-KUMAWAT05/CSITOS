package com.csitos.subject.controller;

import com.csitos.subject.dto.SubjectRequest;
import com.csitos.subject.dto.SubjectResponse;
import com.csitos.subject.dto.SubjectStatusRequest;
import com.csitos.subject.service.SubjectService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/subjects")
public class SubjectController {
    private final SubjectService subjectService;

    public SubjectController(SubjectService subjectService) {
        this.subjectService = subjectService;
    }

    @PostMapping
    public ResponseEntity<SubjectResponse> createSubject(@Valid @RequestBody SubjectRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(subjectService.createSubject(request));
    }

    @GetMapping
    public ResponseEntity<List<SubjectResponse>> getAllSubjects() {
        return ResponseEntity.ok(subjectService.getAllSubjects());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SubjectResponse> getSubjectById(@PathVariable Long id) {
        return ResponseEntity.ok(subjectService.getSubjectById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<SubjectResponse> updateSubject(
            @PathVariable Long id, @Valid @RequestBody SubjectRequest request) {
        return ResponseEntity.ok(subjectService.updateSubject(id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<SubjectResponse> updateSubjectStatus(
            @PathVariable Long id, @Valid @RequestBody SubjectStatusRequest request) {
        return ResponseEntity.ok(subjectService.updateSubjectStatus(id, request.getActive()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSubject(@PathVariable Long id) {
        subjectService.deleteSubject(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/semester/{semester}")
    public ResponseEntity<List<SubjectResponse>> getSubjectsBySemester(
            @PathVariable @Min(1) @Max(8) Integer semester) {
        return ResponseEntity.ok(subjectService.getSubjectsBySemester(semester));
    }

    @GetMapping("/semester/{semester}/active")
    public ResponseEntity<List<SubjectResponse>> getActiveSubjectsBySemester(
            @PathVariable @Min(1) @Max(8) Integer semester) {
        return ResponseEntity.ok(subjectService.getActiveSubjectsBySemester(semester));
    }
}

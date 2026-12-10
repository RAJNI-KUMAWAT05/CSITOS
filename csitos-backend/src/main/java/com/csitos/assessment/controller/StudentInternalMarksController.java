package com.csitos.assessment.controller;

import com.csitos.assessment.dto.StudentInternalMarksResponse;
import com.csitos.assessment.service.StudentMarksService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student/internal-marks")
public class StudentInternalMarksController {
    private final StudentMarksService marksService;

    public StudentInternalMarksController(StudentMarksService marksService) {
        this.marksService = marksService;
    }

    @GetMapping
    public ResponseEntity<StudentInternalMarksResponse> getMyMarks(Authentication authentication) {
        return ResponseEntity.ok(marksService.getMyPublishedMarks(authentication.getName()));
    }
}

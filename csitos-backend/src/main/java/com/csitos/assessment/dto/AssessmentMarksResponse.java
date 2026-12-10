package com.csitos.assessment.dto;

import com.csitos.assessment.entity.Assessment;
import java.util.List;

public record AssessmentMarksResponse(AssessmentResponse assessment, List<StudentMarkRowResponse> students) {
    public AssessmentMarksResponse(Assessment assessment, List<StudentMarkRowResponse> students) {
        this(new AssessmentResponse(assessment), List.copyOf(students));
    }
}

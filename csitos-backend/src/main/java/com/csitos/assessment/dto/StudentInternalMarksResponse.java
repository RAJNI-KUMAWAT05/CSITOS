package com.csitos.assessment.dto;

import java.util.List;

public record StudentInternalMarksResponse(boolean hasPublishedMarks, List<PublishedStudentMarkResponse> marks) {
    public StudentInternalMarksResponse { marks = List.copyOf(marks); }
}

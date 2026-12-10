package com.csitos.assessment.dto;

import com.csitos.assessment.entity.StudentMarks;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record StudentMarkResponse(Long studentId, String enrollmentNumber, String studentName,
                                  Long markId, BigDecimal obtainedMarks, BigDecimal maximumMarks,
                                  BigDecimal percentage, String remarks,
                                  LocalDateTime createdAt, LocalDateTime updatedAt) {
    public StudentMarkResponse(StudentMarks marks) {
        this(marks.getStudent().getId(), marks.getStudent().getEnrollmentNumber(),
                marks.getStudent().getUser().getFullName(), marks.getId(), marks.getObtainedMarks(),
                marks.getAssessment().getMaximumMarks(), percentage(marks), marks.getRemarks(),
                marks.getCreatedAt(), marks.getUpdatedAt());
    }

    public static BigDecimal percentage(StudentMarks marks) {
        return marks.getObtainedMarks().multiply(BigDecimal.valueOf(100))
                .divide(marks.getAssessment().getMaximumMarks(), 2, java.math.RoundingMode.HALF_UP);
    }
}

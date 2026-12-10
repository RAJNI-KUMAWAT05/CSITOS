package com.csitos.assessment.dto;

import com.csitos.assessment.entity.AssessmentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AssessmentRequest(
        AssessmentType assessmentType,
        @NotBlank @Size(max = 9) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
        @NotNull @Min(1) @Max(8) Integer semester,
        @NotNull @DecimalMin(value = "0.0", inclusive = false) @Digits(integer = 5, fraction = 2) BigDecimal maximumMarks,
        @NotNull @Positive Long classId,
        @NotNull @Positive Long subjectId,
        @Positive Long facultyId,
        @NotBlank @Size(max = 100) String assessmentName,
        @Size(max = 1000) String description,
        LocalDate assessmentDate
) {
    public AssessmentRequest(AssessmentType assessmentType, String academicYear, Integer semester,
            BigDecimal maximumMarks, Long classId, Long subjectId, Long facultyId) {
        this(assessmentType, academicYear, semester, maximumMarks, classId, subjectId, facultyId,
                assessmentType == null ? null : assessmentType.name().replace('_', ' '), null, null);
    }
}

package com.csitos.assessment.dto;

import com.csitos.assessment.entity.AssessmentType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PublishedStudentMarkResponse(Long assessmentId, String assessmentName,
                                           AssessmentType assessmentType, String academicYear,
                                           Integer semester, String className,
                                           Long subjectId, String subjectCode, String subjectName,
                                           BigDecimal obtainedMarks, BigDecimal maximumMarks,
                                           BigDecimal percentage, LocalDateTime updatedAt) { }

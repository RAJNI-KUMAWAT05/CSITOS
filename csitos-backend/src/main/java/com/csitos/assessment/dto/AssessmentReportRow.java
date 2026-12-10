package com.csitos.assessment.dto;

import com.csitos.assessment.entity.AssessmentType;
import java.math.BigDecimal;

public record AssessmentReportRow(Long assessmentId, String assessmentType, String assessmentName, AssessmentType type,
                                  String academicYear, Integer semester, String className,
                                  Long subjectId, String subjectCode, String subjectName,
                                  Long studentId, String enrollmentNumber, String studentName,
                                  BigDecimal obtainedMarks, BigDecimal maximumMarks,
                                  BigDecimal percentage, String status) { }

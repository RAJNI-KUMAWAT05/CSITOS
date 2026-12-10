package com.csitos.assessment.dto;

import java.math.BigDecimal;
import java.util.List;

public record AssessmentReportResponse(List<AssessmentReportRow> rows, List<TopStudentReportRow> topStudents, int topCount,
                                      BigDecimal averageMarks, BigDecimal highestMarks,
                                      BigDecimal lowestMarks, long studentsAboveThreshold,
                                      long studentsBelowThreshold, long studentsAbovePercentage,
                                      long studentsBelowPercentage) {
    public AssessmentReportResponse { rows = List.copyOf(rows); topStudents = List.copyOf(topStudents); }
}

package com.csitos.assessment.dto;

import java.math.BigDecimal;

public record TopStudentReportRow(Long studentId, String enrollmentNumber,
                                  String studentName, BigDecimal averagePercentage) { }

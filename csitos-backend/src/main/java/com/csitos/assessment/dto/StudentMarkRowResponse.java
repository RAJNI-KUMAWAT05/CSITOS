package com.csitos.assessment.dto;

import java.math.BigDecimal;

public record StudentMarkRowResponse(Long studentId, String enrollmentNumber, String fullName,
                                     Long markId, BigDecimal obtainedMarks, String remarks) { }

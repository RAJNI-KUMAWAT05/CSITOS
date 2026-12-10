package com.csitos.attendance.dto;

import java.math.BigDecimal;

public record AttendanceSummaryResponse(
        Long studentId,
        String studentName,
        String enrollmentNumber,
        Integer currentSemester,
        String academicYear,
        long totalSessions,
        long presentCount,
        long absentCount,
        long lateCount,
        BigDecimal attendancePercentage
) { }

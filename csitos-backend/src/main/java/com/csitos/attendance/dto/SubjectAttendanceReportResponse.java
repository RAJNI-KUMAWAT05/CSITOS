package com.csitos.attendance.dto;

import java.math.BigDecimal;

public record SubjectAttendanceReportResponse(
        Long subjectId,
        String subjectCode,
        String subjectName,
        long sessionsConducted,
        long totalMarkedRecords,
        long presentCount,
        long absentCount,
        long lateCount,
        BigDecimal attendancePercentage
) { }

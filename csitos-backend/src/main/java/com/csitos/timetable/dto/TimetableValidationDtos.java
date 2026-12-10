package com.csitos.timetable.dto;

import java.util.List;

public final class TimetableValidationDtos {

    private TimetableValidationDtos() {}

    public record ValidationRowInput(
            String academicYear,
            Integer semester,
            String dayOfWeek,
            String startTime,
            String endTime,
            String room,
            String className,
            Long facultyId,
            String subjectName,
            String subjectCode,
            Boolean labAllocated,
            String batchName,
            String sessionType
    ) {}

    public record ValidationBatchRequest(
            Long uploadId,
            List<ValidationRowInput> entries
    ) {}

    public record ValidationIssue(
            int rowIndex,
            String field,
            String severity,
            String message
    ) {}

    public record ValidationReport(
            boolean valid,
            int totalRows,
            int errorCount,
            int warningCount,
            List<ValidationIssue> errors,
            List<ValidationIssue> warnings
    ) {}
}

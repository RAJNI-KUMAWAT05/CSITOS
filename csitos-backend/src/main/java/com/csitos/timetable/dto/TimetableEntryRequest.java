package com.csitos.timetable.dto;

import jakarta.validation.constraints.*;
import java.time.DayOfWeek;
import java.time.LocalTime;

public record TimetableEntryRequest(
    @NotBlank(message = "Academic year is required")
    @Pattern(regexp = "\\d{4}-\\d{4}", message = "Academic year must use YYYY-YYYY format")
    String academicYear,

    @NotNull(message = "Semester is required")
    @Min(value = 1, message = "Semester must be between 1 and 8")
    @Max(value = 8, message = "Semester must be between 1 and 8")
    Integer semester,

    @NotNull(message = "Day of week is required")
    DayOfWeek dayOfWeek,

    @NotNull(message = "Start time is required")
    LocalTime startTime,

    @NotNull(message = "End time is required")
    LocalTime endTime,

    @NotBlank(message = "Room or lab name is required")
    @Size(max = 80, message = "Room or lab name cannot exceed 80 characters")
    String room,

    @NotBlank(message = "Class section is required")
    @Size(max = 30, message = "Class section cannot exceed 30 characters")
    String className,

    @NotNull(message = "Faculty is required")
    @Positive(message = "Faculty ID must be positive")
    Long facultyId,

    @NotBlank(message = "Subject is required")
    @Size(max = 150, message = "Subject name cannot exceed 150 characters")
    String subjectName,

    Boolean labAllocated,

    @Size(max = 30, message = "Batch name cannot exceed 30 characters")
    String batchName,

    @Size(max = 30, message = "Subject code cannot exceed 30 characters")
    String subjectCode,

    @Size(max = 20, message = "Session type cannot exceed 20 characters")
    String sessionType
) {}

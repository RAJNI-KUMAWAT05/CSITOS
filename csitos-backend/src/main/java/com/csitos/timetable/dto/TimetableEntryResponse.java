package com.csitos.timetable.dto;

import com.csitos.timetable.entity.TimetableEntry;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record TimetableEntryResponse(
    Long id,
    String academicYear,
    Integer semester,
    DayOfWeek dayOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    String room,
    String batchName,
    Long classSectionId,
    String className,
    Long facultyId,
    String facultyName,
    String facultyEmployeeId,
    Long subjectId,
    String subjectCode,
    String subjectName,
    String subjectType,
    boolean labAllocated,
    boolean published,
    String status,
    Long uploadId,
    String publishedBy,
    LocalDateTime publishedAt,
    Long labAllocationId,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {
    public static TimetableEntryResponse from(TimetableEntry e) {
        var lab = e.getLabAllocation();
        String batch = lab != null ? lab.getBatchName() : e.getBatchName();
        String effectiveStatus = e.getStatus() != null && !e.getStatus().isBlank()
                ? e.getStatus()
                : (e.isPublished() ? "PUBLISHED" : "DRAFT");
        return new TimetableEntryResponse(
            e.getId(),
            e.getAcademicYear(),
            e.getSemester(),
            e.getDayOfWeek(),
            e.getStartTime(),
            e.getEndTime(),
            e.getRoom(),
            batch,
            e.getClassSection().getId(),
            e.getClassSection().getClassName(),
            e.getFaculty().getId(),
            e.getFaculty().getUser().getFullName(),
            e.getFaculty().getEmployeeId(),
            e.getSubject().getId(),
            e.getSubject().getSubjectCode(),
            e.getSubject().getSubjectName(),
            e.getSubject().getSubjectType().name(),
            lab != null,
            e.isPublished(),
            effectiveStatus,
            e.getUploadId(),
            e.getPublishedBy(),
            e.getPublishedAt(),
            lab != null ? lab.getId() : null,
            e.getCreatedAt(),
            e.getUpdatedAt()
        );
    }
}

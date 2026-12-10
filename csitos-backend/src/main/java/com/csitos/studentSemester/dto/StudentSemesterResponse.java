package com.csitos.studentSemester.dto;

import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record StudentSemesterResponse(
        Long id,
        Long studentId,
        String studentName,
        String enrollmentNumber,
        String academicYear,
        Integer semester,
        LocalDate enrollmentDate,
        StudentSemesterStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public StudentSemesterResponse(StudentSemester assignment) {
        this(assignment.getId(), assignment.getStudent().getId(),
                assignment.getStudent().getUser().getFullName(),
                assignment.getStudent().getEnrollmentNumber(), assignment.getAcademicYear(),
                assignment.getSemester(), assignment.getEnrollmentDate(), assignment.getStatus(),
                assignment.getCreatedAt(), assignment.getUpdatedAt());
    }
}

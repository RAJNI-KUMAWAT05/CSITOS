package com.csitos.attendance.dto;

import com.csitos.studentSemester.entity.StudentSemester;

public record AttendanceRosterEntry(
        Long studentSemesterId,
        Long studentId,
        String studentName,
        String enrollmentNumber,
        Integer semester,
        String academicYear
) {
    public AttendanceRosterEntry(StudentSemester assignment) {
        this(assignment.getId(), assignment.getStudent().getId(),
                assignment.getStudent().getUser().getFullName(),
                assignment.getStudent().getEnrollmentNumber(), assignment.getSemester(),
                assignment.getAcademicYear());
    }
}

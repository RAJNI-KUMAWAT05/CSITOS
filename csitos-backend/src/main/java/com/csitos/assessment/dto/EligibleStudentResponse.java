package com.csitos.assessment.dto;

import com.csitos.classroom.entity.StudentClassAssignment;

public record EligibleStudentResponse(Long studentId, String enrollmentNumber,
                                      String fullName, String email) {
    public EligibleStudentResponse(StudentClassAssignment assignment) {
        this(assignment.getStudent().getId(), assignment.getStudent().getEnrollmentNumber(),
                assignment.getStudent().getUser().getFullName(), assignment.getStudent().getUser().getEmail());
    }
}

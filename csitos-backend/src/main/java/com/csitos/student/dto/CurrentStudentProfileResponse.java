package com.csitos.student.dto;

import com.csitos.config.DepartmentConfiguration;
import com.csitos.student.entity.Student;

public record CurrentStudentProfileResponse(
        Long studentId,
        String enrollmentNumber,
        String fullName,
        String email,
        Integer semester,
        String academicYear,
        String phoneNumber,
        String departmentName
) {
    public CurrentStudentProfileResponse(Student student) {
        this(student.getId(), student.getEnrollmentNumber(), student.getUser().getFullName(),
                student.getUser().getEmail(), student.getSemester(), student.getAcademicYear(),
                student.getPhoneNumber(), DepartmentConfiguration.NAME);
    }
}

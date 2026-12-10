package com.csitos.student.dto;

import com.csitos.config.DepartmentConfiguration;
import com.csitos.student.entity.Student;

public class StudentResponse {

    private final Long id;
    private final String enrollmentNumber;
    private final String departmentName;
    private final Integer semester;
    private final String academicYear;
    private final String phoneNumber;
    private final Long userId;
    private final String fullName;
    private final String email;

    public StudentResponse(Student student) {
        this.id = student.getId();
        this.enrollmentNumber = student.getEnrollmentNumber();
        this.departmentName = DepartmentConfiguration.NAME;
        this.semester = student.getSemester();
        this.academicYear = student.getAcademicYear();
        this.phoneNumber = student.getPhoneNumber();
        this.userId = student.getUser().getId();
        this.fullName = student.getUser().getFullName();
        this.email = student.getUser().getEmail();
    }

    public Long getId() {
        return id;
    }

    public String getEnrollmentNumber() {
        return enrollmentNumber;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public Integer getSemester() {
        return semester;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public Long getUserId() {
        return userId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }
}

package com.csitos.student.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;

public class StudentRequest {

    @NotBlank(message = "Enrollment number is required")
    @Size(max = 30, message = "Enrollment number cannot exceed 30 characters")
    private String enrollmentNumber;

    @NotNull(message = "Semester is required")
    @Min(value = 1, message = "Semester must be between 1 and 8")
    @Max(value = 8, message = "Semester must be between 1 and 8")
    private Integer semester;

    @NotBlank(message = "Academic year is required")
    @Size(max = 20, message = "Academic year cannot exceed 20 characters")
    private String academicYear;

    @Size(max = 20, message = "Phone number cannot exceed 20 characters")
    private String phoneNumber;

    @NotNull(message = "User ID is required")
    private Long userId;

    @Size(max=100, message="Full name cannot exceed 100 characters")
    private String fullName;

    @Email(message="Email must be valid")
    @Size(max=150, message="Email cannot exceed 150 characters")
    private String email;

    public StudentRequest() {
    }

    public String getEnrollmentNumber() {
        return enrollmentNumber;
    }

    public void setEnrollmentNumber(String enrollmentNumber) {
        this.enrollmentNumber = enrollmentNumber;
    }

    public Integer getSemester() {
        return semester;
    }

    public void setSemester(Integer semester) {
        this.semester = semester;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public Long getUserId() {
        return userId;
    }

    public String getFullName(){return fullName;}
    public void setFullName(String value){fullName=value;}
    public String getEmail(){return email;}
    public void setEmail(String value){email=value;}

    public void setUserId(Long userId) {
        this.userId = userId;
    }
}

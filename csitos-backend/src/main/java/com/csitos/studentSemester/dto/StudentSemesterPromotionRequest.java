package com.csitos.studentSemester.dto;

import jakarta.validation.constraints.Pattern;

public class StudentSemesterPromotionRequest {
    @Pattern(regexp = "\\s*\\d{4}-\\d{4}\\s*", message = "Academic year must use YYYY-YYYY format")
    private String academicYear;

    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
}

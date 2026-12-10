package com.csitos.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class SelfAttendanceRequest {
    @NotBlank(message = "Session code is required")
    @Pattern(regexp = "(?i)CSIT-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}",
            message = "Enter a valid CSITOS attendance code")
    private String sessionCode;

    @NotBlank(message = "Enrollment number is required")
    @Size(max = 30)
    private String enrollmentNumber;

    public String getSessionCode() { return sessionCode; }
    public void setSessionCode(String sessionCode) { this.sessionCode = sessionCode; }
    public String getEnrollmentNumber() { return enrollmentNumber; }
    public void setEnrollmentNumber(String enrollmentNumber) { this.enrollmentNumber = enrollmentNumber; }
}

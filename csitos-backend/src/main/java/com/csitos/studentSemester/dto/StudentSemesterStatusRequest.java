package com.csitos.studentSemester.dto;

import com.csitos.studentSemester.entity.StudentSemesterStatus;
import jakarta.validation.constraints.NotNull;

public class StudentSemesterStatusRequest {
    @NotNull(message = "Assignment status is required")
    private StudentSemesterStatus status;

    public StudentSemesterStatus getStatus() { return status; }
    public void setStatus(StudentSemesterStatus status) { this.status = status; }
}

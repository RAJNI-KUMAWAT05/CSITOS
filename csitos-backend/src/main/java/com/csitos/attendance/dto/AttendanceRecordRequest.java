package com.csitos.attendance.dto;

import com.csitos.attendance.entity.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class AttendanceRecordRequest {
    @NotNull(message = "Student-semester assignment ID is required")
    @Positive(message = "Student-semester assignment ID must be positive")
    private Long studentSemesterId;

    @NotNull(message = "Attendance status is required")
    private AttendanceStatus status;

    @Size(max = 500, message = "Remarks cannot exceed 500 characters")
    private String remarks;

    @Size(max = 500, message = "Correction reason cannot exceed 500 characters")
    private String reason;

    public Long getStudentSemesterId() { return studentSemesterId; }
    public void setStudentSemesterId(Long studentSemesterId) { this.studentSemesterId = studentSemesterId; }
    public AttendanceStatus getStatus() { return status; }
    public void setStatus(AttendanceStatus status) { this.status = status; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}

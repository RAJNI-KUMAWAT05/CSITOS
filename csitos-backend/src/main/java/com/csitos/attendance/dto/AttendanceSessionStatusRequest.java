package com.csitos.attendance.dto;

import com.csitos.attendance.entity.AttendanceSessionStatus;
import jakarta.validation.constraints.NotNull;

public class AttendanceSessionStatusRequest {
    @NotNull(message = "Session status is required")
    private AttendanceSessionStatus status;

    public AttendanceSessionStatus getStatus() { return status; }
    public void setStatus(AttendanceSessionStatus status) { this.status = status; }
}

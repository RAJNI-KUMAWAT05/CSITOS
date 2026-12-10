package com.csitos.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public class BulkAttendanceRequest {
    @NotEmpty(message = "At least one attendance record is required")
    @Size(max = 500, message = "A batch cannot exceed 500 attendance records")
    @Valid
    private List<AttendanceRecordRequest> records;

    public List<AttendanceRecordRequest> getRecords() { return records; }
    public void setRecords(List<AttendanceRecordRequest> records) { this.records = records; }
}

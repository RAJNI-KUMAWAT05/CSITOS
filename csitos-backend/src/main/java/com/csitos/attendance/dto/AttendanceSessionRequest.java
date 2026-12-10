package com.csitos.attendance.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import com.csitos.attendance.entity.AttendanceSessionType;
import java.time.LocalDate;
import java.time.LocalTime;

public class AttendanceSessionRequest {
    @NotNull(message = "Faculty-subject assignment ID is required")
    @Positive(message = "Faculty-subject assignment ID must be positive")
    private Long facultySubjectId;

    @Positive(message = "Class section ID must be positive")
    private Long classSectionId;

    @NotNull(message = "Session date is required")
    private LocalDate sessionDate;

    @NotNull(message = "Session number is required")
    @Positive(message = "Session number must be positive")
    private Integer sessionNumber;

    @NotNull(message = "Start time is required")
    private LocalTime startTime;

    private LocalTime endTime;

    @Min(value = 5, message = "Session duration must be at least 5 minutes")
    @Max(value = 480, message = "Session duration cannot exceed 8 hours")
    private Integer durationMinutes = 90;

    private AttendanceSessionType sessionType = AttendanceSessionType.THEORY;

    @Size(max = 120)
    private String title;

    @Size(max = 120)
    private String location;

    @AssertTrue(message = "Start time must be before end time")
    public boolean isTimeRangeValid() {
        return endTime == null || startTime != null && startTime.isBefore(endTime);
    }

    public Long getFacultySubjectId() { return facultySubjectId; }
    public void setFacultySubjectId(Long facultySubjectId) { this.facultySubjectId = facultySubjectId; }
    public Long getClassSectionId() { return classSectionId; }
    public void setClassSectionId(Long classSectionId) { this.classSectionId = classSectionId; }
    public LocalDate getSessionDate() { return sessionDate; }
    public void setSessionDate(LocalDate sessionDate) { this.sessionDate = sessionDate; }
    public Integer getSessionNumber() { return sessionNumber; }
    public void setSessionNumber(Integer sessionNumber) { this.sessionNumber = sessionNumber; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
    public AttendanceSessionType getSessionType() { return sessionType; }
    public void setSessionType(AttendanceSessionType sessionType) { this.sessionType = sessionType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
}

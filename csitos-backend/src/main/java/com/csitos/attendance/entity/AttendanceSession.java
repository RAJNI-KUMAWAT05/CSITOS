package com.csitos.attendance.entity;

import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.classroom.entity.ClassSection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "attendance_sessions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_attendance_session_assignment_date_number",
                        columnNames = {"faculty_subject_id", "session_date", "session_number"}),
                @UniqueConstraint(name = "uk_attendance_session_code", columnNames = "session_code")
        },
        indexes = {
                @Index(name = "idx_attendance_sessions_assignment", columnList = "faculty_subject_id"),
                @Index(name = "idx_attendance_sessions_class_section", columnList = "class_section_id"),
                @Index(name = "idx_attendance_sessions_date", columnList = "session_date"),
                @Index(name = "idx_attendance_sessions_status", columnList = "status")
        })
public class AttendanceSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "session_code", nullable = false, length = 11)
    private String sessionCode;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "faculty_subject_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendance_sessions_faculty_subject"))
    private FacultySubject facultySubject;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_section_id", foreignKey = @ForeignKey(name = "fk_attendance_sessions_class_section"))
    private ClassSection classSection;

    @NotNull
    @Column(name = "session_date", nullable = false)
    private LocalDate sessionDate;

    @NotNull
    @Positive
    @Column(name = "session_number", nullable = false)
    private Integer sessionNumber;

    @NotNull
    @Column(name = "start_time", nullable = false)
    private java.time.LocalTime startTime;

    @Column(name = "end_time")
    private java.time.LocalTime endTime;

    @NotNull
    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes = 90;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "session_type", nullable = false, length = 20)
    private AttendanceSessionType sessionType = AttendanceSessionType.THEORY;

    @Column(length = 120)
    private String title;

    @Column(length = 120)
    private String location;

    @NotNull
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttendanceSessionStatus status = AttendanceSessionStatus.OPEN;

    @Column(name = "created_by_email", nullable = false, length = 150)
    private String createdByEmail;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "closed_by_email", length = 150)
    private String closedByEmail;

    @Column(name = "finalized_at")
    private LocalDateTime finalizedAt;

    @Column(name = "finalized_by_email", length = 150)
    private String finalizedByEmail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = com.csitos.attendance.util.AttendanceTime.now();
        if (status == null) status = AttendanceSessionStatus.OPEN;
    }

    @PreUpdate
    protected void onUpdate() { updatedAt = com.csitos.attendance.util.AttendanceTime.now(); }

    public AttendanceSession() { }
    public Long getId() { return id; }
    public String getSessionCode() { return sessionCode; }
    public void setSessionCode(String sessionCode) { this.sessionCode = sessionCode; }
    public FacultySubject getFacultySubject() { return facultySubject; }
    public void setFacultySubject(FacultySubject facultySubject) { this.facultySubject = facultySubject; }
    public ClassSection getClassSection() { return classSection; }
    public void setClassSection(ClassSection classSection) { this.classSection = classSection; }
    public LocalDate getSessionDate() { return sessionDate; }
    public void setSessionDate(LocalDate sessionDate) { this.sessionDate = sessionDate; }
    public Integer getSessionNumber() { return sessionNumber; }
    public void setSessionNumber(Integer sessionNumber) { this.sessionNumber = sessionNumber; }
    public java.time.LocalTime getStartTime() { return startTime; }
    public void setStartTime(java.time.LocalTime startTime) { this.startTime = startTime; }
    public java.time.LocalTime getEndTime() { return endTime; }
    public void setEndTime(java.time.LocalTime endTime) { this.endTime = endTime; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
    public AttendanceSessionType getSessionType() { return sessionType; }
    public void setSessionType(AttendanceSessionType sessionType) { this.sessionType = sessionType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public AttendanceSessionStatus getStatus() { return status; }
    public void setStatus(AttendanceSessionStatus status) { this.status = status; }
    public String getCreatedByEmail() { return createdByEmail; }
    public void setCreatedByEmail(String createdByEmail) { this.createdByEmail = createdByEmail; }
    public LocalDateTime getClosedAt() { return closedAt; }
    public void setClosedAt(LocalDateTime closedAt) { this.closedAt = closedAt; }
    public String getClosedByEmail() { return closedByEmail; }
    public void setClosedByEmail(String closedByEmail) { this.closedByEmail = closedByEmail; }
    public LocalDateTime getFinalizedAt() { return finalizedAt; }
    public void setFinalizedAt(LocalDateTime finalizedAt) { this.finalizedAt = finalizedAt; }
    public String getFinalizedByEmail() { return finalizedByEmail; }
    public void setFinalizedByEmail(String finalizedByEmail) { this.finalizedByEmail = finalizedByEmail; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}

package com.csitos.attendance.entity;

import com.csitos.studentSemester.entity.StudentSemester;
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
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

@Entity
@Table(name = "attendance_records",
        uniqueConstraints = @UniqueConstraint(name = "uk_attendance_session_student_semester",
                columnNames = {"attendance_session_id", "student_semester_id"}),
        indexes = {
                @Index(name = "idx_attendance_records_session", columnList = "attendance_session_id"),
                @Index(name = "idx_attendance_records_student_semester", columnList = "student_semester_id"),
                @Index(name = "idx_attendance_records_status", columnList = "status")
        })
public class AttendanceRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attendance_session_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendance_records_session"))
    private AttendanceSession attendanceSession;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_semester_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendance_records_student_semester"))
    private StudentSemester studentSemester;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttendanceStatus status;

    @Column(name = "marked_at", nullable = false, updatable = false)
    private LocalDateTime markedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Size(max = 500)
    @Column(length = 500)
    private String remarks;

    @PrePersist
    protected void onCreate() { markedAt = updatedAt = com.csitos.attendance.util.AttendanceTime.now(); }

    @PreUpdate
    protected void onUpdate() { updatedAt = com.csitos.attendance.util.AttendanceTime.now(); }

    public AttendanceRecord() { }
    public Long getId() { return id; }
    public AttendanceSession getAttendanceSession() { return attendanceSession; }
    public void setAttendanceSession(AttendanceSession attendanceSession) { this.attendanceSession = attendanceSession; }
    public StudentSemester getStudentSemester() { return studentSemester; }
    public void setStudentSemester(StudentSemester studentSemester) { this.studentSemester = studentSemester; }
    public AttendanceStatus getStatus() { return status; }
    public void setStatus(AttendanceStatus status) { this.status = status; }
    public LocalDateTime getMarkedAt() { return markedAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
}

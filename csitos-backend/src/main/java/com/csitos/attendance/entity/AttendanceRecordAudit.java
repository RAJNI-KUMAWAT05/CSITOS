package com.csitos.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "attendance_record_audits", indexes = @Index(name = "idx_attendance_audits_record", columnList = "attendance_record_id"))
public class AttendanceRecordAudit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attendance_record_id", nullable = false, foreignKey = @ForeignKey(name = "fk_attendance_audits_record"))
    private AttendanceRecord attendanceRecord;
    @Enumerated(EnumType.STRING) @Column(name = "previous_status", nullable = false, length = 20)
    private AttendanceStatus previousStatus;
    @Enumerated(EnumType.STRING) @Column(name = "new_status", nullable = false, length = 20)
    private AttendanceStatus newStatus;
    @Column(name = "changed_by_email", nullable = false, length = 150) private String changedByEmail;
    @Column(nullable = false, length = 500) private String reason;
    @Column(name = "changed_at", nullable = false, updatable = false) private LocalDateTime changedAt;
    @PrePersist void onCreate() { changedAt = com.csitos.attendance.util.AttendanceTime.now(); }
    public void setAttendanceRecord(AttendanceRecord value) { attendanceRecord = value; }
    public void setPreviousStatus(AttendanceStatus value) { previousStatus = value; }
    public void setNewStatus(AttendanceStatus value) { newStatus = value; }
    public void setChangedByEmail(String value) { changedByEmail = value; }
    public void setReason(String value) { reason = value; }
}

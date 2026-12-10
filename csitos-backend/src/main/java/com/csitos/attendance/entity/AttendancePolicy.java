package com.csitos.attendance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

@Entity
@Table(name = "attendance_settings")
public class AttendancePolicy {
    @Id
    private Long id = 1L;

    @DecimalMin("0.00")
    @DecimalMax("100.00")
    @Column(name = "low_attendance_threshold", nullable = false, precision = 5, scale = 2)
    private BigDecimal lowAttendanceThreshold = new BigDecimal("75.00");

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public BigDecimal getLowAttendanceThreshold() { return lowAttendanceThreshold; }
    public void setLowAttendanceThreshold(BigDecimal lowAttendanceThreshold) {
        this.lowAttendanceThreshold = lowAttendanceThreshold;
    }
}

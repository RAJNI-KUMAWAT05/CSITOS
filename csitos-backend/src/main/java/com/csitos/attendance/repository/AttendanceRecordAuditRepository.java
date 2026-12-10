package com.csitos.attendance.repository;

import com.csitos.attendance.entity.AttendanceRecordAudit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRecordAuditRepository extends JpaRepository<AttendanceRecordAudit, Long> { }

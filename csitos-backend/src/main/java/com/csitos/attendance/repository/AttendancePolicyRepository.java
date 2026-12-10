package com.csitos.attendance.repository;

import com.csitos.attendance.entity.AttendancePolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendancePolicyRepository extends JpaRepository<AttendancePolicy, Long> { }

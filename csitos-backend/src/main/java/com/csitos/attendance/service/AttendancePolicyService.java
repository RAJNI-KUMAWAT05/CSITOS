package com.csitos.attendance.service;

import com.csitos.attendance.dto.AttendanceThresholdResponse;
import com.csitos.attendance.entity.AttendancePolicy;
import com.csitos.attendance.repository.AttendancePolicyRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttendancePolicyService {
    private static final BigDecimal DEFAULT_THRESHOLD = new BigDecimal("75.00");
    private final AttendancePolicyRepository repository;

    public AttendancePolicyService(AttendancePolicyRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    public AttendanceThresholdResponse getThreshold() {
        return new AttendanceThresholdResponse(repository.findById(1L)
                .map(AttendancePolicy::getLowAttendanceThreshold).orElse(DEFAULT_THRESHOLD));
    }

    @Transactional
    public AttendanceThresholdResponse updateThreshold(BigDecimal threshold) {
        AttendancePolicy policy = repository.findById(1L).orElseGet(() -> {
            AttendancePolicy created = new AttendancePolicy();
            created.setId(1L);
            return created;
        });
        policy.setLowAttendanceThreshold(threshold);
        return new AttendanceThresholdResponse(repository.save(policy).getLowAttendanceThreshold());
    }
}

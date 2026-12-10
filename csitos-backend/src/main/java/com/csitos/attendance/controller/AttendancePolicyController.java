package com.csitos.attendance.controller;

import com.csitos.attendance.dto.AttendanceThresholdRequest;
import com.csitos.attendance.dto.AttendanceThresholdResponse;
import com.csitos.attendance.service.AttendancePolicyService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/attendance/threshold")
public class AttendancePolicyController {
    private final AttendancePolicyService service;

    public AttendancePolicyController(AttendancePolicyService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<AttendanceThresholdResponse> getThreshold() {
        return ResponseEntity.ok(service.getThreshold());
    }

    @PatchMapping
    public ResponseEntity<AttendanceThresholdResponse> updateThreshold(
            @Valid @RequestBody AttendanceThresholdRequest request) {
        return ResponseEntity.ok(service.updateThreshold(request.thresholdPercent()));
    }
}

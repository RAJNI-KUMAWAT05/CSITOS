package com.csitos.attendance.controller;

import com.csitos.attendance.dto.AttendanceRecordRequest;
import com.csitos.attendance.dto.AttendanceRecordResponse;
import com.csitos.attendance.dto.AttendanceSummaryResponse;
import com.csitos.attendance.dto.BulkAttendanceRequest;
import com.csitos.attendance.dto.SubjectAttendanceReportResponse;
import com.csitos.attendance.dto.SelfAttendanceRequest;
import com.csitos.attendance.service.AttendanceRecordService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceRecordController {
    private final AttendanceRecordService recordService;

    public AttendanceRecordController(AttendanceRecordService recordService) {
        this.recordService = recordService;
    }

    @PostMapping("/mark")
    public ResponseEntity<AttendanceRecordResponse> markOwnAttendance(
            @Valid @RequestBody SelfAttendanceRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(recordService.markOwnAttendance(request, authentication.getName()));
    }

    @PostMapping("/sessions/{sessionId}/records")
    public ResponseEntity<AttendanceRecordResponse> markAttendance(
            @PathVariable Long sessionId, @Valid @RequestBody AttendanceRecordRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(recordService.markAttendance(
                sessionId, request, authentication.getName(), isAdmin(authentication)));
    }

    @PostMapping("/sessions/{sessionId}/records/bulk")
    public ResponseEntity<List<AttendanceRecordResponse>> markBulkAttendance(
            @PathVariable Long sessionId, @Valid @RequestBody BulkAttendanceRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(recordService.markBulkAttendance(
                sessionId, request, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/sessions/{sessionId}/records")
    public ResponseEntity<List<AttendanceRecordResponse>> getSessionAttendance(
            @PathVariable Long sessionId, Authentication authentication) {
        return ResponseEntity.ok(recordService.getAttendanceBySession(
                sessionId, authentication.getName(), isAdmin(authentication)));
    }

    @PutMapping("/records/{recordId}")
    public ResponseEntity<AttendanceRecordResponse> updateAttendance(
            @PathVariable Long recordId, @Valid @RequestBody AttendanceRecordRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(recordService.updateAttendance(
                recordId, request, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/students/{studentId}/records")
    public ResponseEntity<List<AttendanceRecordResponse>> getStudentAttendance(
            @PathVariable Long studentId, Authentication authentication) {
        return ResponseEntity.ok(recordService.getAttendanceByStudent(
                studentId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/students/{studentId}/summary")
    public ResponseEntity<AttendanceSummaryResponse> getStudentSummary(
            @PathVariable Long studentId, Authentication authentication) {
        return ResponseEntity.ok(recordService.getStudentAttendanceSummary(
                studentId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/subjects/{subjectId}/report")
    public ResponseEntity<SubjectAttendanceReportResponse> getSubjectReport(
            @PathVariable Long subjectId, Authentication authentication) {
        return ResponseEntity.ok(recordService.getSubjectAttendanceReport(
                subjectId, authentication.getName(), isAdmin(authentication)));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }
}

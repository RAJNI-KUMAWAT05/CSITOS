package com.csitos.attendance.controller;

import com.csitos.attendance.dto.AttendanceRosterEntry;
import com.csitos.attendance.dto.AttendanceSessionRequest;
import com.csitos.attendance.dto.AttendanceSessionResponse;
import com.csitos.attendance.dto.AttendanceSessionStatusRequest;
import com.csitos.attendance.service.AttendanceRecordService;
import com.csitos.attendance.service.AttendanceSessionService;
import com.csitos.classroom.dto.ClassResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/attendance/sessions")
public class AttendanceSessionController {
    private final AttendanceSessionService sessionService;
    private final AttendanceRecordService recordService;

    public AttendanceSessionController(AttendanceSessionService sessionService,
                                       AttendanceRecordService recordService) {
        this.sessionService = sessionService;
        this.recordService = recordService;
    }

    @PostMapping
    public ResponseEntity<AttendanceSessionResponse> createSession(
            @Valid @RequestBody AttendanceSessionRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sessionService.createSession(
                request, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping
    public ResponseEntity<List<AttendanceSessionResponse>> getSessions(Authentication authentication) {
        return ResponseEntity.ok(sessionService.getAllSessions(authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/eligible-count/{facultySubjectId}")
    public ResponseEntity<Long> getEligibleStudentCount(
            @PathVariable Long facultySubjectId, @RequestParam(required = false) Long classSectionId,
            Authentication authentication) {
        return ResponseEntity.ok(sessionService.getEligibleStudentCount(
                facultySubjectId, classSectionId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/classes")
    public ResponseEntity<List<ClassResponse>> getSessionClasses(Authentication authentication) {
        return ResponseEntity.ok(sessionService.getSessionClasses(
                authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/faculty/{facultyId}")
    public ResponseEntity<List<AttendanceSessionResponse>> getSessionsByFaculty(
            @PathVariable Long facultyId, Authentication authentication) {
        return ResponseEntity.ok(sessionService.getSessionsByFaculty(
                facultyId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/subject/{subjectId}")
    public ResponseEntity<List<AttendanceSessionResponse>> getSessionsBySubject(
            @PathVariable Long subjectId, Authentication authentication) {
        return ResponseEntity.ok(sessionService.getSessionsBySubject(
                subjectId, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/date/{date}")
    public ResponseEntity<List<AttendanceSessionResponse>> getSessionsByDate(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication authentication) {
        return ResponseEntity.ok(sessionService.getSessionsByDate(
                date, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/{id}/roster")
    public ResponseEntity<List<AttendanceRosterEntry>> getRoster(
            @PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(recordService.getSessionRoster(
                id, authentication.getName(), isAdmin(authentication)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AttendanceSessionResponse> getSession(
            @PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(sessionService.getSessionById(
                id, authentication.getName(), isAdmin(authentication)));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<AttendanceSessionResponse> updateSessionStatus(
            @PathVariable Long id, @Valid @RequestBody AttendanceSessionStatusRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(sessionService.updateSessionStatus(
                id, request.getStatus(), authentication.getName(), isAdmin(authentication)));
    }

    @PostMapping("/{id}/finalize")
    public ResponseEntity<AttendanceSessionResponse> finalizeSession(
            @PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(sessionService.finalizeSession(
                id, authentication.getName(), isAdmin(authentication)));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }
}

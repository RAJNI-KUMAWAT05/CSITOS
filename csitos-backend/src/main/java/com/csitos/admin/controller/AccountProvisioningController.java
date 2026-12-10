package com.csitos.admin.controller;

import com.csitos.admin.dto.FacultyAccountProvisionRequest;
import com.csitos.admin.dto.ProvisionableAccountResponse;
import com.csitos.admin.dto.StudentAccountProvisionRequest;
import com.csitos.admin.dto.StudentPasswordResetRequest;
import com.csitos.admin.service.AccountProvisioningService;
import com.csitos.faculty.dto.FacultyResponse;
import com.csitos.student.dto.StudentResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/provisioning")
public class AccountProvisioningController {
    private final AccountProvisioningService provisioningService;

    public AccountProvisioningController(AccountProvisioningService provisioningService) {
        this.provisioningService = provisioningService;
    }

    @GetMapping("/student-users")
    public ResponseEntity<List<ProvisionableAccountResponse>> getAvailableStudentAccounts() {
        return ResponseEntity.ok(provisioningService.availableStudentAccounts());
    }

    @GetMapping("/faculty-users")
    public ResponseEntity<List<ProvisionableAccountResponse>> getAvailableFacultyAccounts() {
        return ResponseEntity.ok(provisioningService.availableFacultyAccounts());
    }

    @PostMapping("/students")
    public ResponseEntity<StudentResponse> createStudentAccount(
            @Valid @RequestBody StudentAccountProvisionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(provisioningService.createStudentAccount(request));
    }

    @PutMapping("/students/{studentId}/password")
    public ResponseEntity<Void> setStudentTemporaryPassword(
            @PathVariable Long studentId,
            @Valid @RequestBody StudentPasswordResetRequest request) {
        provisioningService.setStudentTemporaryPassword(studentId, request.temporaryPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/faculty")
    public ResponseEntity<FacultyResponse> provisionFacultyAccount(
            @Valid @RequestBody FacultyAccountProvisionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(provisioningService.provisionFacultyAccount(request));
    }
}

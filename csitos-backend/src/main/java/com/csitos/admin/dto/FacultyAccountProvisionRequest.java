package com.csitos.admin.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record FacultyAccountProvisionRequest(
        Long userId,
        @Size(max = 100) String fullName,
        @Email @Size(max = 150) String email,
        @Size(min = 8) String password,
        @NotBlank @Size(max = 30) String employeeId,
        @NotBlank @Size(max = 100) String designation,
        @Size(max = 100) String specialization,
        @Size(max = 20) String phoneNumber,
        LocalDate joiningDate
) { }

package com.csitos.admin.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StudentAccountProvisionRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(min = 8) String password,
        @NotBlank @Size(max = 30) String enrollmentNumber,
        @NotNull @Min(1) @Max(8) Integer semester,
        @NotBlank @Size(max = 20) String academicYear,
        @Size(max = 20) String phoneNumber
) { }

package com.csitos.classroom.dto;
import jakarta.validation.constraints.*;
public record StudentImportRow(@NotBlank @Size(max=100) String fullName,@NotBlank @Size(max=30) String enrollmentNumber,@NotBlank @Email @Size(max=150) String email,@Size(max=20) String phoneNumber,@NotNull @Min(1) @Max(8) Integer semester,@NotBlank @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@NotBlank String className){}

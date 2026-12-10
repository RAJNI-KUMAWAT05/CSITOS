package com.csitos.faculty.dto;

import com.csitos.faculty.entity.Faculty;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record FacultyResponse(
        Long id,
        String employeeId,
        String fullName,
        String email,
        String designation,
        String specialization,
        String phoneNumber,
        LocalDate joiningDate,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public FacultyResponse(Faculty faculty) {
        this(faculty.getId(), faculty.getEmployeeId(), faculty.getUser().getFullName(),
                faculty.getUser().getEmail(), faculty.getDesignation(), faculty.getSpecialization(),
                faculty.getPhoneNumber(), faculty.getJoiningDate(), faculty.getCreatedAt(), faculty.getUpdatedAt());
    }
}

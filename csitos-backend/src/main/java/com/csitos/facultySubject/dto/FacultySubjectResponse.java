package com.csitos.facultySubject.dto;

import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.subject.entity.SubjectType;
import java.time.LocalDateTime;

public record FacultySubjectResponse(
        Long id,
        Long facultyId,
        String facultyName,
        String employeeId,
        Long subjectId,
        String subjectCode,
        String subjectName,
        SubjectType subjectType,
        String academicYear,
        Integer semester,
        LocalDateTime assignedAt
) {
    public FacultySubjectResponse(FacultySubject assignment) {
        this(assignment.getId(), assignment.getFaculty().getId(),
                assignment.getFaculty().getUser().getFullName(),
                assignment.getFaculty().getEmployeeId(), assignment.getSubject().getId(),
                assignment.getSubject().getSubjectCode(), assignment.getSubject().getSubjectName(),
                assignment.getSubject().getSubjectType(), assignment.getAcademicYear(),
                assignment.getSemester(), assignment.getAssignedAt());
    }
}

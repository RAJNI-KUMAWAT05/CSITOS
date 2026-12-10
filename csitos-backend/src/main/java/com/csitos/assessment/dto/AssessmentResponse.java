package com.csitos.assessment.dto;

import com.csitos.assessment.entity.Assessment;
import com.csitos.assessment.entity.AssessmentType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AssessmentResponse(
        Long id,
        AssessmentType assessmentType,
        String assessmentName,
        String description,
        java.time.LocalDate assessmentDate,
        String academicYear,
        Integer semester,
        BigDecimal maximumMarks,
        Long classId,
        String className,
        Long subjectId,
        String subjectCode,
        String subjectName,
        Long facultyId,
        String facultyName,
        boolean published,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public AssessmentResponse(Long id, AssessmentType assessmentType, String academicYear, Integer semester,
            BigDecimal maximumMarks, Long classId, String className, Long subjectId, String subjectCode,
            String subjectName, Long facultyId, String facultyName, boolean published,
            LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(id, assessmentType, assessmentType == null ? null : assessmentType.name().replace('_', ' '),
                null, null, academicYear, semester, maximumMarks, classId, className, subjectId,
                subjectCode, subjectName, facultyId, facultyName, published, createdAt, updatedAt);
    }

    public AssessmentResponse(Assessment assessment) {
        this(assessment.getId(), assessment.getAssessmentType(), assessment.getAssessmentName(),
                assessment.getDescription(), assessment.getAssessmentDate(), assessment.getAcademicYear(),
                assessment.getSemester(), assessment.getMaximumMarks(), assessment.getClassSection().getId(),
                assessment.getClassSection().getClassName(), assessment.getSubject().getId(),
                assessment.getSubject().getSubjectCode(), assessment.getSubject().getSubjectName(),
                assessment.getFaculty().getId(), assessment.getFaculty().getUser().getFullName(),
                assessment.isPublished(), assessment.getCreatedAt(), assessment.getUpdatedAt());
    }
}

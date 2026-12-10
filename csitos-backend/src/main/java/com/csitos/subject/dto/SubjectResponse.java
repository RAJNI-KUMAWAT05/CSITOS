package com.csitos.subject.dto;

import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SubjectResponse(
        Long id,
        String subjectCode,
        String subjectName,
        SubjectType subjectType,
        Integer semester,
        BigDecimal credits,
        String description,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public SubjectResponse(Subject subject) {
        this(subject.getId(), subject.getSubjectCode(), subject.getSubjectName(), subject.getSubjectType(),
                subject.getSemester(), subject.getCredits(), subject.getDescription(), subject.isActive(),
                subject.getCreatedAt(), subject.getUpdatedAt());
    }
}

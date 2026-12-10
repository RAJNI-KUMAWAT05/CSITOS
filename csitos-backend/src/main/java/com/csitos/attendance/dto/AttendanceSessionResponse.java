package com.csitos.attendance.dto;

import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceSessionStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import com.csitos.attendance.entity.AttendanceSessionType;

public record AttendanceSessionResponse(
        Long id,
        Long facultySubjectId,
        Long classSectionId,
        String className,
        Long facultyId,
        String facultyName,
        Long subjectId,
        String subjectCode,
        String subjectName,
        String academicYear,
        Integer semester,
        LocalDate sessionDate,
        Integer sessionNumber,
        LocalTime startTime,
        LocalTime endTime,
        AttendanceSessionStatus status,
        long totalStudents,
        long presentCount,
        long absentCount,
        long lateCount,
        LocalDateTime createdAt,
        String sessionCode,
        Integer durationMinutes,
        AttendanceSessionType sessionType,
        String title,
        String location,
        LocalDateTime expiresAt,
        LocalDateTime closedAt,
        LocalDateTime finalizedAt,
        String createdByEmail
) {
    public AttendanceSessionResponse(AttendanceSession session, long totalStudents,
                                     long presentCount, long absentCount, long lateCount) {
        this(session.getId(), session.getFacultySubject().getId(),
                session.getClassSection() == null ? null : session.getClassSection().getId(),
                session.getClassSection() == null ? null : session.getClassSection().getClassName(),
                session.getFacultySubject().getFaculty().getId(),
                session.getFacultySubject().getFaculty().getUser().getFullName(),
                session.getFacultySubject().getSubject().getId(),
                session.getFacultySubject().getSubject().getSubjectCode(),
                session.getFacultySubject().getSubject().getSubjectName(),
                session.getFacultySubject().getAcademicYear(), session.getFacultySubject().getSemester(),
                session.getSessionDate(), session.getSessionNumber(), session.getStartTime(), session.getEndTime(),
                effectiveStatus(session), totalStudents, presentCount, absentCount, lateCount, session.getCreatedAt(),
                session.getSessionCode(), session.getDurationMinutes(), session.getSessionType(), session.getTitle(),
                session.getLocation(), session.getExpiresAt(), session.getClosedAt(), session.getFinalizedAt(),
                session.getCreatedByEmail());
    }

    private static AttendanceSessionStatus effectiveStatus(AttendanceSession session) {
        if (session.getStatus() == AttendanceSessionStatus.OPEN && session.getExpiresAt() != null
                && !com.csitos.attendance.util.AttendanceTime.now().isBefore(session.getExpiresAt())) {
            return AttendanceSessionStatus.EXPIRED;
        }
        return session.getStatus();
    }
}

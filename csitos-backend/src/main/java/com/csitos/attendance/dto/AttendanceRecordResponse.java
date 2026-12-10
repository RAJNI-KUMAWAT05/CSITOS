package com.csitos.attendance.dto;

import com.csitos.attendance.entity.AttendanceRecord;
import com.csitos.attendance.entity.AttendanceStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.csitos.attendance.entity.AttendanceSessionType;

public record AttendanceRecordResponse(
        Long id,
        Long attendanceSessionId,
        Long studentId,
        String studentName,
        String enrollmentNumber,
        Long studentSemesterId,
        Long subjectId,
        String subjectName,
        String facultyName,
        String academicYear,
        Integer semester,
        LocalDate sessionDate,
        AttendanceStatus status,
        LocalDateTime markedAt,
        LocalDateTime updatedAt,
        String remarks,
        String subjectCode,
        AttendanceSessionType sessionType,
        LocalDateTime sessionFinalizedAt
) {
    public AttendanceRecordResponse(AttendanceRecord record) {
        this(record.getId(), record.getAttendanceSession().getId(),
                record.getStudentSemester().getStudent().getId(),
                record.getStudentSemester().getStudent().getUser().getFullName(),
                record.getStudentSemester().getStudent().getEnrollmentNumber(),
                record.getStudentSemester().getId(),
                record.getAttendanceSession().getFacultySubject().getSubject().getId(),
                record.getAttendanceSession().getFacultySubject().getSubject().getSubjectName(),
                record.getAttendanceSession().getFacultySubject().getFaculty().getUser().getFullName(),
                record.getStudentSemester().getAcademicYear(), record.getStudentSemester().getSemester(),
                record.getAttendanceSession().getSessionDate(), record.getStatus(), record.getMarkedAt(),
                record.getUpdatedAt(), record.getRemarks(),
                record.getAttendanceSession().getFacultySubject().getSubject().getSubjectCode(),
                record.getAttendanceSession().getSessionType(), record.getAttendanceSession().getFinalizedAt());
    }
}

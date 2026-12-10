package com.csitos.attendance.repository;

import com.csitos.attendance.entity.AttendanceRecord;
import com.csitos.attendance.entity.AttendanceStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {
    boolean existsByAttendanceSession_IdAndStudentSemester_Id(Long sessionId, Long studentSemesterId);

    @EntityGraph(attributePaths = {"attendanceSession.facultySubject.faculty.user",
            "attendanceSession.facultySubject.subject", "studentSemester.student.user"})
    Optional<AttendanceRecord> findByAttendanceSession_IdAndStudentSemester_Id(
            Long sessionId, Long studentSemesterId);

    @EntityGraph(attributePaths = {"attendanceSession.facultySubject.faculty.user",
            "attendanceSession.facultySubject.subject", "studentSemester.student.user"})
    @Query("select record from AttendanceRecord record where record.id = :recordId")
    Optional<AttendanceRecord> findByIdWithDetails(@Param("recordId") Long recordId);

    @EntityGraph(attributePaths = {"attendanceSession.facultySubject.faculty.user",
            "attendanceSession.facultySubject.subject", "studentSemester.student.user"})
    List<AttendanceRecord> findByAttendanceSession_IdOrderByStudentSemester_Student_EnrollmentNumberAsc(
            Long sessionId);

    @EntityGraph(attributePaths = {"attendanceSession.facultySubject.faculty.user",
            "attendanceSession.facultySubject.subject", "studentSemester.student.user"})
    List<AttendanceRecord> findByStudentSemester_Student_IdOrderByAttendanceSession_SessionDateDesc(Long studentId);

    @EntityGraph(attributePaths = {"attendanceSession.facultySubject.faculty.user",
            "attendanceSession.facultySubject.subject", "studentSemester.student.user"})
    List<AttendanceRecord> findByStudentSemester_IdOrderByAttendanceSession_SessionDateDesc(Long studentSemesterId);

    @EntityGraph(attributePaths = {"attendanceSession.facultySubject.faculty.user",
            "attendanceSession.facultySubject.subject", "studentSemester.student.user"})
    List<AttendanceRecord> findByAttendanceSession_FacultySubject_Subject_IdOrderByAttendanceSession_SessionDateDesc(
            Long subjectId);

    @EntityGraph(attributePaths = {"attendanceSession.facultySubject.faculty.user",
            "attendanceSession.facultySubject.subject", "studentSemester.student.user"})
    List<AttendanceRecord> findByAttendanceSession_FacultySubject_Subject_IdAndStudentSemester_AcademicYearAndStudentSemester_Semester(
            Long subjectId, String academicYear, Integer semester);

    List<AttendanceRecord> findByAttendanceSession_IdAndStudentSemester_IdIn(
            Long sessionId, Collection<Long> studentSemesterIds);

    long countByAttendanceSession_IdAndStatus(Long sessionId, AttendanceStatus status);
    long countByStudentSemester_Student_Id(Long studentId);
    long countByStudentSemester_Student_IdAndStatus(Long studentId, AttendanceStatus status);
    long countByStudentSemester_IdAndStatus(Long studentSemesterId, AttendanceStatus status);

    @Query("select r.attendanceSession.id as sessionId, "
            + "sum(case when r.status = :present then 1 else 0 end) as presentCount, "
            + "sum(case when r.status = :absent then 1 else 0 end) as absentCount, "
            + "sum(case when r.status = :late then 1 else 0 end) as lateCount "
            + "from AttendanceRecord r where r.attendanceSession.id in :sessionIds "
            + "group by r.attendanceSession.id")
    List<SessionAttendanceCounts> countStatusesBySessionIds(
            @Param("sessionIds") Collection<Long> sessionIds,
            @Param("present") AttendanceStatus present,
            @Param("absent") AttendanceStatus absent,
            @Param("late") AttendanceStatus late);

    interface SessionAttendanceCounts {
        Long getSessionId();
        Long getPresentCount();
        Long getAbsentCount();
        Long getLateCount();
    }
}

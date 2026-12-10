
package com.csitos.attendance.repository;

import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceSessionStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceSessionRepository extends JpaRepository<AttendanceSession, Long> {
    long countByFacultySubject_Subject_Id(Long subjectId);
    boolean existsBySessionCode(String sessionCode);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    Optional<AttendanceSession> findBySessionCodeIgnoreCase(String sessionCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AttendanceSession session where upper(session.sessionCode) = upper(:code)")
    Optional<AttendanceSession> findBySessionCodeForUpdate(@Param("code") String code);

    boolean existsByFacultySubject_IdAndSessionDateAndSessionNumber(
            Long facultySubjectId, LocalDate sessionDate, Integer sessionNumber);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findByFacultySubject_IdOrderBySessionDateDescStartTimeDesc(Long facultySubjectId);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findBySessionDateOrderByStartTimeAsc(LocalDate sessionDate);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findByFacultySubject_AcademicYearAndFacultySubject_SemesterOrderBySessionDateDesc(
            String academicYear, Integer semester);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findByStatusOrderBySessionDateDescStartTimeDesc(AttendanceSessionStatus status);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findByFacultySubject_Faculty_IdOrderBySessionDateDescStartTimeDesc(Long facultyId);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findByFacultySubject_Subject_IdOrderBySessionDateDescStartTimeDesc(Long subjectId);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findByFacultySubject_Faculty_IdAndSessionDateOrderByStartTimeAsc(
            Long facultyId, LocalDate sessionDate);

    @EntityGraph(attributePaths = {"facultySubject.faculty.user", "facultySubject.subject"})
    List<AttendanceSession> findAllByOrderBySessionDateDescStartTimeDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AttendanceSession session where session.id = :sessionId")
    Optional<AttendanceSession> findByIdForUpdate(@Param("sessionId") Long sessionId);
}

package com.csitos.timetable.repository;

import com.csitos.timetable.entity.TimetableEntry;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TimetableEntryRepository extends JpaRepository<TimetableEntry, Long> {

    @EntityGraph(attributePaths = {"classSection", "faculty", "faculty.user", "subject", "labAllocation"})
    List<TimetableEntry> findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc();

    @EntityGraph(attributePaths = {"classSection", "faculty", "faculty.user", "subject", "labAllocation"})
    Optional<TimetableEntry> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"classSection", "faculty", "faculty.user", "subject", "labAllocation"})
    List<TimetableEntry> findByFaculty_User_EmailIgnoreCaseOrderByAcademicYearDescDayOfWeekAscStartTimeAsc(String email);

    @EntityGraph(attributePaths = {"classSection", "faculty", "faculty.user", "subject", "labAllocation"})
    List<TimetableEntry> findByClassSection_IdOrderByAcademicYearDescDayOfWeekAscStartTimeAsc(Long classSectionId);

    @EntityGraph(attributePaths = {"classSection", "faculty", "faculty.user", "subject", "labAllocation"})
    List<TimetableEntry> findByUploadIdOrderByDayOfWeekAscStartTimeAsc(Long uploadId);

    @EntityGraph(attributePaths = {"classSection", "faculty", "faculty.user", "subject", "labAllocation"})
    @Query("select t from TimetableEntry t where t.academicYear = :academicYear and t.dayOfWeek = :dayOfWeek "
         + "and t.startTime < :endTime and t.endTime > :startTime and (:excludeId is null or t.id <> :excludeId)")
    List<TimetableEntry> findOverlappingEntries(
            @Param("academicYear") String academicYear,
            @Param("dayOfWeek") DayOfWeek dayOfWeek,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId
    );
}

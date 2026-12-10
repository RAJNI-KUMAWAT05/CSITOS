package com.csitos.timetable.repository;
import com.csitos.timetable.entity.FacultyAvailabilityResponse;
import java.time.LocalDate;import java.util.*;
import org.springframework.data.jpa.repository.*;import org.springframework.data.repository.query.Param;
public interface FacultyAvailabilityRepository extends JpaRepository<FacultyAvailabilityResponse,Long>{
 Optional<FacultyAvailabilityResponse> findByTimetableEntry_IdAndClassDate(Long entryId,LocalDate date);
 @EntityGraph(attributePaths={"timetableEntry","timetableEntry.classSection","timetableEntry.subject","timetableEntry.faculty","timetableEntry.faculty.user","confirmedFaculty","confirmedFaculty.user"})
 @Query("select a from FacultyAvailabilityResponse a where a.classDate=:date and a.timetableEntry.classSection.id=:classId") List<FacultyAvailabilityResponse> findForClass(@Param("date") LocalDate date,@Param("classId") Long classId);
}

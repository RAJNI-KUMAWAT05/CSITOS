package com.csitos.timetable.repository;
import com.csitos.timetable.entity.SubstituteRequest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;import org.springframework.data.jpa.repository.*;
public interface SubstituteRequestRepository extends JpaRepository<SubstituteRequest,Long>{
 @EntityGraph(attributePaths={"timetableEntry","timetableEntry.classSection","timetableEntry.subject","timetableEntry.faculty","timetableEntry.faculty.user","substituteFaculty","substituteFaculty.user"})
 List<SubstituteRequest> findBySubstituteFaculty_User_EmailIgnoreCaseOrderByCreatedAtDesc(String email);
 @EntityGraph(attributePaths={"timetableEntry","timetableEntry.classSection","timetableEntry.subject","originalFaculty","originalFaculty.user","substituteFaculty","substituteFaculty.user"})
 List<SubstituteRequest> findByStatusAndCreatedAtBefore(String status,LocalDateTime cutoff);
 @EntityGraph(attributePaths={"timetableEntry","timetableEntry.classSection","timetableEntry.subject","originalFaculty","originalFaculty.user","substituteFaculty","substituteFaculty.user"})
 List<SubstituteRequest> findByStatusInOrderByCreatedAtDesc(List<String> statuses);
 long countByStatus(String status);
 @EntityGraph(attributePaths={"originalFaculty","originalFaculty.user","substituteFaculty","substituteFaculty.user","timetableEntry"})
 List<SubstituteRequest> findByTimetableEntry_IdAndClassDate(Long entryId,LocalDate classDate);
 @EntityGraph(attributePaths={"timetableEntry"})
 List<SubstituteRequest> findBySubstituteFaculty_IdAndClassDateAndStatus(Long substituteFacultyId,LocalDate classDate,String status);
}

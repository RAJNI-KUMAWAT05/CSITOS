package com.csitos.assessment.repository;

import com.csitos.assessment.entity.Assessment;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    boolean existsByClassSection_IdAndSubject_IdAndAcademicYearAndSemesterAndAssessmentType(
            Long classId, Long subjectId, String academicYear, Integer semester,
            com.csitos.assessment.entity.AssessmentType assessmentType);

    boolean existsByClassSection_IdAndSubject_IdAndAcademicYearAndSemesterAndAssessmentNameIgnoreCase(
            Long classId, Long subjectId, String academicYear, Integer semester, String assessmentName);

    @EntityGraph(attributePaths = {"classSection", "subject", "faculty", "faculty.user"})
    List<Assessment> findAllByOrderByAcademicYearDescSemesterAscIdAsc();

    @EntityGraph(attributePaths = {"classSection", "subject", "faculty", "faculty.user"})
    List<Assessment> findByFaculty_IdOrderByAcademicYearDescSemesterAscIdAsc(Long facultyId);

    @EntityGraph(attributePaths = {"classSection", "subject", "faculty", "faculty.user"})
    Optional<Assessment> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assessment a where a.id = :id")
    Optional<Assessment> findByIdForUpdate(@Param("id") Long id);
}

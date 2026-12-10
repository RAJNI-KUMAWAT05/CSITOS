package com.csitos.classroom.repository;
import com.csitos.classroom.entity.StudentClassAssignment;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface StudentClassAssignmentRepository extends JpaRepository<StudentClassAssignment,Long>{
 @EntityGraph(attributePaths={"student","student.user","classSection","classSection.facultyInCharge","classSection.facultyInCharge.user"}) List<StudentClassAssignment> findByClassSection_IdAndAcademicYearAndActiveTrueOrderByStudent_EnrollmentNumberAsc(Long id,String year);
 @EntityGraph(attributePaths={"student","student.user","classSection","classSection.facultyInCharge","classSection.facultyInCharge.user"}) Optional<StudentClassAssignment> findByStudent_IdAndAcademicYearAndActiveTrue(Long studentId,String year);
 boolean existsByStudent_IdAndAcademicYearAndActiveTrue(Long studentId,String year);
 long countByClassSection_IdAndAcademicYearAndActiveTrue(Long classSectionId,String academicYear);
 Optional<StudentClassAssignment> findByStudent_IdAndClassSection_IdAndAcademicYear(Long studentId,Long classId,String year);
 Optional<StudentClassAssignment> findByStudent_IdAndClassSection_IdAndAcademicYearAndActiveTrue(Long studentId,Long classId,String year);
 @Query("select a from StudentClassAssignment a join fetch a.classSection c join fetch c.facultyInCharge f join fetch f.user where a.student.user.email = :email and a.academicYear = :year and a.active = true") Optional<StudentClassAssignment> findActiveByStudentEmail(@Param("email") String email,@Param("year") String year);
}

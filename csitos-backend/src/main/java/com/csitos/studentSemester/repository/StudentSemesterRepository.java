package com.csitos.studentSemester.repository;

import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentSemesterRepository extends JpaRepository<StudentSemester, Long> {
    long countBySemesterAndAcademicYearAndStatus(Integer semester, String academicYear,
                                                 StudentSemesterStatus status);
    @EntityGraph(attributePaths = {"student.user"})
    List<StudentSemester> findBySemesterAndAcademicYearOrderByStudent_EnrollmentNumberAsc(
            Integer semester, String academicYear);
    List<StudentSemester> findByStudent_IdOrderByAcademicYearDescSemesterAsc(Long studentId);
    List<StudentSemester> findByAcademicYearOrderBySemesterAsc(String academicYear);
    List<StudentSemester> findBySemesterOrderByAcademicYearDesc(Integer semester);
    List<StudentSemester> findByStatusOrderByAcademicYearDescSemesterAsc(StudentSemesterStatus status);
    Optional<StudentSemester> findByStudent_IdAndStatus(Long studentId, StudentSemesterStatus status);
    boolean existsByStudent_IdAndAcademicYearAndSemester(Long studentId, String academicYear, Integer semester);
    @EntityGraph(attributePaths = {"student.user"})
    List<StudentSemester> findBySemesterAndAcademicYearAndStatusOrderByStudent_EnrollmentNumberAsc(
            Integer semester, String academicYear, StudentSemesterStatus status);
    List<StudentSemester> findByStudent_IdAndAcademicYearOrderBySemesterAsc(Long studentId, String academicYear);

    @EntityGraph(attributePaths = {"student.user"})
    @Query("select ss from StudentSemester ss join com.csitos.classroom.entity.StudentClassAssignment ca "
            + "on ca.student.id = ss.student.id where ca.classSection.id = :classId "
            + "and ca.academicYear = :year and ca.active = true and ss.academicYear = :year "
            + "and ss.semester = :semester order by ss.student.enrollmentNumber asc")
    List<StudentSemester> findByClassAndAcademicPeriod(@Param("classId") Long classId,
            @Param("year") String year, @Param("semester") Integer semester);

    @Query("select count(ss.id) from StudentSemester ss join com.csitos.classroom.entity.StudentClassAssignment ca "
            + "on ca.student.id = ss.student.id where ca.classSection.id = :classId "
            + "and ca.academicYear = :year and ca.active = true and ss.academicYear = :year "
            + "and ss.semester = :semester and ss.status = :status")
    long countByClassAndAcademicPeriod(@Param("classId") Long classId, @Param("year") String year,
            @Param("semester") Integer semester, @Param("status") StudentSemesterStatus status);

    @Query("select case when count(ca.id) > 0 then true else false end from com.csitos.classroom.entity.StudentClassAssignment ca "
            + "where ca.student.id = :studentId and ca.classSection.id = :classId "
            + "and ca.academicYear = :year and ca.active = true")
    boolean existsActiveClassAssignment(@Param("studentId") Long studentId,
            @Param("classId") Long classId, @Param("year") String year);

    @Query("select assignment.student.id from StudentSemester assignment where assignment.id = :assignmentId")
    Optional<Long> findStudentIdByAssignmentId(@Param("assignmentId") Long assignmentId);

    @Query("select assignment.academicYear as academicYear, assignment.semester as semester, "
            + "count(assignment.id) as studentCount from StudentSemester assignment "
            + "where assignment.status = :status group by assignment.academicYear, assignment.semester")
    List<CurrentRosterCount> countCurrentStudentsByAcademicPeriod(
            @Param("status") StudentSemesterStatus status);

    interface CurrentRosterCount {
        String getAcademicYear();
        Integer getSemester();
        Long getStudentCount();
    }

}

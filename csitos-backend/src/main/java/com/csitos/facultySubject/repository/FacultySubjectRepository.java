package com.csitos.facultySubject.repository;

import com.csitos.facultySubject.entity.FacultySubject;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacultySubjectRepository extends JpaRepository<FacultySubject, Long> {
    boolean existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
            Long facultyId, Long subjectId, String academicYear, Integer semester);
    boolean existsByFaculty_IdAndSubject_Id(Long facultyId, Long subjectId);
    List<FacultySubject> findAllByOrderByAcademicYearDescSemesterAsc();
    List<FacultySubject> findByFaculty_IdOrderByAcademicYearDescSemesterAsc(Long facultyId);
    List<FacultySubject> findBySubject_IdOrderByAcademicYearDescSemesterAsc(Long subjectId);
    List<FacultySubject> findByAcademicYearOrderBySemesterAsc(String academicYear);
    List<FacultySubject> findByFaculty_IdAndAcademicYearOrderBySemesterAsc(Long facultyId, String academicYear);
    List<FacultySubject> findBySubject_IdAndAcademicYearOrderBySemesterAsc(Long subjectId, String academicYear);
}

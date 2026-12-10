package com.csitos.classroom.repository;
import com.csitos.classroom.entity.ClassSection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface ClassSectionRepository extends JpaRepository<ClassSection,Long>{ Optional<ClassSection> findByClassNameIgnoreCaseAndAcademicYear(String className,String academicYear); List<ClassSection> findAllByOrderByAcademicYearDescClassNameAsc(); List<ClassSection> findByActiveTrueOrderByAcademicYearDescClassNameAsc(); List<ClassSection> findByFacultyInCharge_User_EmailIgnoreCaseAndActiveTrue(String email); }

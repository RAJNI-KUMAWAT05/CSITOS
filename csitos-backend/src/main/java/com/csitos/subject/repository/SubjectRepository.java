package com.csitos.subject.repository;

import com.csitos.subject.entity.Subject;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubjectRepository extends JpaRepository<Subject, Long> {
    Optional<Subject> findBySubjectCode(String subjectCode);
    boolean existsBySubjectCode(String subjectCode);
    boolean existsBySubjectCodeAndIdNot(String subjectCode, Long id);
    List<Subject> findBySemesterOrderBySubjectCodeAsc(Integer semester);
    List<Subject> findBySemesterAndActiveTrueOrderBySubjectCodeAsc(Integer semester);
}

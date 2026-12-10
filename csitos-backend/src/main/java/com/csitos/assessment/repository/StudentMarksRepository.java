package com.csitos.assessment.repository;

import com.csitos.assessment.entity.StudentMarks;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

public interface StudentMarksRepository extends JpaRepository<StudentMarks, Long> {
    @EntityGraph(attributePaths = {"student", "student.user"})
    List<StudentMarks> findByAssessment_Id(Long assessmentId);

    java.util.Optional<StudentMarks> findByAssessment_IdAndStudent_Id(Long assessmentId, Long studentId);

    @EntityGraph(attributePaths = {"assessment", "assessment.classSection", "assessment.subject", "student", "student.user"})
    List<StudentMarks> findByAssessment_IdIn(Collection<Long> assessmentIds);

    @EntityGraph(attributePaths = {"assessment", "assessment.classSection", "assessment.subject", "student", "student.user"})
    List<StudentMarks> findByStudent_User_EmailIgnoreCaseAndAssessment_PublishedTrue(String email);
}

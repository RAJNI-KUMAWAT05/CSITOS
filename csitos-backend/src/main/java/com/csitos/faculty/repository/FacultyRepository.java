package com.csitos.faculty.repository;

import com.csitos.faculty.entity.Faculty;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface FacultyRepository extends JpaRepository<Faculty, Long> {
    Optional<Faculty> findByEmployeeId(String employeeId);
    boolean existsByEmployeeId(String employeeId);
    boolean existsByEmployeeIdIgnoreCase(String employeeId);
    boolean existsByEmployeeIdAndIdNot(String employeeId, Long id);
    boolean existsByEmployeeIdIgnoreCaseAndIdNot(String employeeId, Long id);
    boolean existsByUser_Id(Long userId);
    Optional<Faculty> findByUser_Email(String email);
    Optional<Faculty> findByUser_EmailIgnoreCase(String email);
    List<Faculty> findAllByOrderByEmployeeIdAsc();
}

package com.csitos.student.repository;

import com.csitos.student.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long> {

    Optional<Student> findByEnrollmentNumber(String enrollmentNumber);

    boolean existsByEnrollmentNumber(String enrollmentNumber);

    boolean existsByEnrollmentNumberIgnoreCase(String enrollmentNumber);

    boolean existsByEnrollmentNumberAndIdNot(String enrollmentNumber, Long id);

    boolean existsByEnrollmentNumberIgnoreCaseAndIdNot(String enrollmentNumber, Long id);

    Optional<Student> findByUser_Id(Long userId);

    boolean existsByUser_Id(Long userId);

    Optional<Student> findByUser_Email(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select student from Student student where student.id = :studentId")
    Optional<Student> findByIdForUpdate(@Param("studentId") Long studentId);

    List<Student> findAllByOrderByEnrollmentNumberAsc();
}

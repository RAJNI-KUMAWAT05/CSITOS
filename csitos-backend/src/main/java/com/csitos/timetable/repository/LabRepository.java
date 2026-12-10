package com.csitos.timetable.repository;
import com.csitos.timetable.entity.Lab;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface LabRepository extends JpaRepository<Lab,Long> {
    Optional<Lab> findByNumberIgnoreCase(String number);
    Optional<Lab> findByNameIgnoreCase(String name);
}

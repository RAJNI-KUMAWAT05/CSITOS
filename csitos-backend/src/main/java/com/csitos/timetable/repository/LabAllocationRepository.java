package com.csitos.timetable.repository;

import com.csitos.timetable.entity.LabAllocation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LabAllocationRepository extends JpaRepository<LabAllocation, Long> {
    Optional<LabAllocation> findByTimetableEntry_Id(Long timetableEntryId);
}

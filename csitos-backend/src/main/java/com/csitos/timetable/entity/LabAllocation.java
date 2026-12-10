package com.csitos.timetable.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "lab_allocations",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lab_allocation_timetable_entry", columnNames = "timetable_entry_id")
    }
)
public class LabAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_name", nullable = false, length = 30)
    private String batchName;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "timetable_entry_id", nullable = false, foreignKey = @ForeignKey(name = "fk_lab_allocation_timetable_entry"))
    private TimetableEntry timetableEntry;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getBatchName() { return batchName; }
    public void setBatchName(String batchName) { this.batchName = batchName; }
    public TimetableEntry getTimetableEntry() { return timetableEntry; }
    public void setTimetableEntry(TimetableEntry timetableEntry) { this.timetableEntry = timetableEntry; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

package com.csitos.timetable.entity;

import com.csitos.classroom.entity.ClassSection;
import com.csitos.faculty.entity.Faculty;
import com.csitos.subject.entity.Subject;
import jakarta.persistence.*;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(
    name = "timetable_entries",
    indexes = {
        @Index(name = "idx_timetable_class_year", columnList = "class_section_id, academic_year"),
        @Index(name = "idx_timetable_faculty", columnList = "faculty_id"),
        @Index(name = "idx_timetable_room", columnList = "room"),
        @Index(name = "idx_timetable_year_day", columnList = "academic_year, day_of_week")
    }
)
public class TimetableEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "academic_year", nullable = false, length = 9)
    private String academicYear;

    @Column(nullable = false)
    private Integer semester;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 12)
    private DayOfWeek dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(nullable = false, length = 80)
    private String room;

    @Column(name = "batch_name", length = 30)
    private String batchName;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean published = true;

    @Column(length = 20)
    private String status = "PUBLISHED";

    @Column(name = "upload_id")
    private Long uploadId;

    @Column(name = "published_by", length = 150)
    private String publishedBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_section_id", nullable = false, foreignKey = @ForeignKey(name = "fk_timetable_class_section"))
    private ClassSection classSection;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "faculty_id", nullable = false, foreignKey = @ForeignKey(name = "fk_timetable_faculty"))
    private Faculty faculty;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false, foreignKey = @ForeignKey(name = "fk_timetable_subject"))
    private Subject subject;

    @OneToOne(mappedBy = "timetableEntry", cascade = CascadeType.ALL, orphanRemoval = true)
    private LabAllocation labAllocation;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }
    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(DayOfWeek dayOfWeek) { this.dayOfWeek = dayOfWeek; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public String getRoom() { return room; }
    public void setRoom(String room) { this.room = room; }
    public String getBatchName() { return batchName; }
    public void setBatchName(String batchName) { this.batchName = batchName; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) {
        this.published = published;
        this.status = published ? "PUBLISHED" : "DRAFT";
    }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getUploadId() { return uploadId; }
    public void setUploadId(Long uploadId) { this.uploadId = uploadId; }
    public String getPublishedBy() { return publishedBy; }
    public void setPublishedBy(String publishedBy) { this.publishedBy = publishedBy; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
    public ClassSection getClassSection() { return classSection; }
    public void setClassSection(ClassSection classSection) { this.classSection = classSection; }
    public Faculty getFaculty() { return faculty; }
    public void setFaculty(Faculty faculty) { this.faculty = faculty; }
    public Subject getSubject() { return subject; }
    public void setSubject(Subject subject) { this.subject = subject; }
    public LabAllocation getLabAllocation() { return labAllocation; }
    public void setLabAllocation(LabAllocation labAllocation) { this.labAllocation = labAllocation; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}

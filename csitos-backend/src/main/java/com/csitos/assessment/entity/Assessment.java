package com.csitos.assessment.entity;

import com.csitos.classroom.entity.ClassSection;
import com.csitos.faculty.entity.Faculty;
import com.csitos.subject.entity.Subject;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.annotations.Check;

@Entity
@Table(name = "assessments",
        uniqueConstraints = @UniqueConstraint(name = "uk_assessment_class_subject_period_name",
                columnNames = {"class_section_id", "subject_id", "academic_year", "semester", "assessment_name"}),
        indexes = {
                @Index(name = "idx_assessments_faculty", columnList = "faculty_id"),
                @Index(name = "idx_assessments_period", columnList = "academic_year,semester")
        })
@Check(name = "ck_assessments_maximum_marks_positive", constraints = "maximum_marks > 0")
public class Assessment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "assessment_type", nullable = false, length = 30)
    private AssessmentType assessmentType;

    @jakarta.validation.constraints.Size(max = 100)
    // Nullable for Hibernate ddl-auto=update against legacy rows; V4 backfills and enforces NOT NULL.
    @Column(name = "assessment_name", length = 100)
    private String assessmentName;

    @jakarta.validation.constraints.Size(max = 1000)
    @Column(length = 1000)
    private String description;

    @Column(name = "assessment_date")
    private java.time.LocalDate assessmentDate;

    @NotNull
    @Size(max = 9)
    @Pattern(regexp = "\\d{4}-\\d{4}")
    @Column(name = "academic_year", nullable = false, length = 9)
    private String academicYear;

    @NotNull
    @Min(1)
    @Max(8)
    @Column(nullable = false)
    private Integer semester;

    @NotNull
    @DecimalMin(value = "0.0", inclusive = false)
    @Column(name = "maximum_marks", nullable = false, precision = 7, scale = 2)
    private BigDecimal maximumMarks;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_section_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_assessments_class_section"))
    private ClassSection classSection;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_assessments_subject"))
    private Subject subject;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "faculty_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_assessments_faculty"))
    private Faculty faculty;

    @Column(name = "published", nullable = false)
    private boolean published;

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
    public AssessmentType getAssessmentType() { return assessmentType; }
    public void setAssessmentType(AssessmentType assessmentType) { this.assessmentType = assessmentType; }
    public String getAssessmentName() { return assessmentName; }
    public void setAssessmentName(String assessmentName) { this.assessmentName = assessmentName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public java.time.LocalDate getAssessmentDate() { return assessmentDate; }
    public void setAssessmentDate(java.time.LocalDate assessmentDate) { this.assessmentDate = assessmentDate; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }
    public BigDecimal getMaximumMarks() { return maximumMarks; }
    public void setMaximumMarks(BigDecimal maximumMarks) { this.maximumMarks = maximumMarks; }
    public ClassSection getClassSection() { return classSection; }
    public void setClassSection(ClassSection classSection) { this.classSection = classSection; }
    public Subject getSubject() { return subject; }
    public void setSubject(Subject subject) { this.subject = subject; }
    public Faculty getFaculty() { return faculty; }
    public void setFaculty(Faculty faculty) { this.faculty = faculty; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}

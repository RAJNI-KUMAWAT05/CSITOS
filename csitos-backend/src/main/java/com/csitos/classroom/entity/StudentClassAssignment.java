package com.csitos.classroom.entity;

import com.csitos.student.entity.Student;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="student_class_assignments", uniqueConstraints=@UniqueConstraint(name="uk_student_class_year_history",columnNames={"student_id","academic_year","class_section_id"}), indexes={@Index(name="idx_student_class_student",columnList="student_id"),@Index(name="idx_student_class_class_year",columnList="class_section_id,academic_year,active")})
public class StudentClassAssignment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="student_id",nullable=false,foreignKey=@ForeignKey(name="fk_student_class_student")) private Student student;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="class_section_id",nullable=false,foreignKey=@ForeignKey(name="fk_student_class_section")) private ClassSection classSection;
    @Column(name="academic_year",nullable=false,length=9) private String academicYear;
    @Column(name="assigned_at",nullable=false,updatable=false) private LocalDateTime assignedAt;
    @Column(nullable=false) private boolean active=true;
    @PrePersist void create(){assignedAt=LocalDateTime.now();}
    public Long getId(){return id;} public Student getStudent(){return student;} public void setStudent(Student v){student=v;} public ClassSection getClassSection(){return classSection;} public void setClassSection(ClassSection v){classSection=v;} public String getAcademicYear(){return academicYear;} public void setAcademicYear(String v){academicYear=v;} public LocalDateTime getAssignedAt(){return assignedAt;} public boolean isActive(){return active;} public void setActive(boolean v){active=v;}
}

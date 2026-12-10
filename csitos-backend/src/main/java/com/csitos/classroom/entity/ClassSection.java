package com.csitos.classroom.entity;

import com.csitos.faculty.entity.Faculty;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="class_sections", uniqueConstraints=@UniqueConstraint(name="uk_class_sections_name_year", columnNames={"class_name","academic_year"}), indexes=@Index(name="idx_class_sections_faculty", columnList="faculty_in_charge_id"))
public class ClassSection {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="class_name",nullable=false,length=30) private String className;
    @Column(nullable=false) private Integer semester;
    @Column(name="academic_year",nullable=false,length=9) private String academicYear;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="faculty_in_charge_id", foreignKey=@ForeignKey(name="fk_class_sections_faculty")) private Faculty facultyInCharge;
    @Column(nullable=false) private boolean active=true;
    @Column(name="created_at",nullable=false,updatable=false) private LocalDateTime createdAt;
    @Column(name="updated_at",nullable=false) private LocalDateTime updatedAt;
    @PrePersist void create(){createdAt=updatedAt=LocalDateTime.now();}
    @PreUpdate void update(){updatedAt=LocalDateTime.now();}
    public Long getId(){return id;} public String getClassName(){return className;} public void setClassName(String v){className=v;} public Integer getSemester(){return semester;} public void setSemester(Integer v){semester=v;} public String getAcademicYear(){return academicYear;} public void setAcademicYear(String v){academicYear=v;} public Faculty getFacultyInCharge(){return facultyInCharge;} public void setFacultyInCharge(Faculty v){facultyInCharge=v;} public boolean isActive(){return active;} public void setActive(boolean v){active=v;} public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getUpdatedAt(){return updatedAt;}
}

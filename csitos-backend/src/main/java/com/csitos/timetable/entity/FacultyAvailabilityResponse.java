package com.csitos.timetable.entity;
import com.csitos.faculty.entity.Faculty;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="faculty_availability_responses",uniqueConstraints=@UniqueConstraint(name="uk_faculty_entry_date",columnNames={"timetable_entry_id","class_date"}))
public class FacultyAvailabilityResponse {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="timetable_entry_id",nullable=false) private TimetableEntry timetableEntry;
 @Column(name="class_date",nullable=false) private LocalDate classDate;
 @Column(nullable=false,length=24) private String status="PENDING";
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="confirmed_faculty_id") private Faculty confirmedFaculty;
 @Column(name="updated_at",nullable=false) private LocalDateTime updatedAt;
 @PrePersist @PreUpdate void stamp(){updatedAt=LocalDateTime.now();}
 public Long getId(){return id;} public TimetableEntry getTimetableEntry(){return timetableEntry;} public void setTimetableEntry(TimetableEntry v){timetableEntry=v;} public LocalDate getClassDate(){return classDate;} public void setClassDate(LocalDate v){classDate=v;} public String getStatus(){return status;} public void setStatus(String v){status=v;} public Faculty getConfirmedFaculty(){return confirmedFaculty;} public void setConfirmedFaculty(Faculty v){confirmedFaculty=v;} public LocalDateTime getUpdatedAt(){return updatedAt;}
}

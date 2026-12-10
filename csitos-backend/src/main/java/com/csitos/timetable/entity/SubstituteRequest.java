package com.csitos.timetable.entity;
import com.csitos.faculty.entity.Faculty;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="substitute_requests")
public class SubstituteRequest {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="timetable_entry_id",nullable=false) private TimetableEntry timetableEntry;
 @Column(name="class_date",nullable=false) private LocalDate classDate;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="original_faculty_id",nullable=false) private Faculty originalFaculty;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="substitute_faculty_id",nullable=false) private Faculty substituteFaculty;
 @Column(length=500) private String reason;
 @Column(nullable=false,length=24) private String status="PENDING";
 @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
 @Column(name="responded_at") private LocalDateTime respondedAt;
 @PrePersist void create(){createdAt=LocalDateTime.now();}
 public Long getId(){return id;} public TimetableEntry getTimetableEntry(){return timetableEntry;} public void setTimetableEntry(TimetableEntry v){timetableEntry=v;} public LocalDate getClassDate(){return classDate;} public void setClassDate(LocalDate v){classDate=v;} public Faculty getOriginalFaculty(){return originalFaculty;} public void setOriginalFaculty(Faculty v){originalFaculty=v;} public Faculty getSubstituteFaculty(){return substituteFaculty;} public void setSubstituteFaculty(Faculty v){substituteFaculty=v;} public String getReason(){return reason;} public void setReason(String v){reason=v;} public String getStatus(){return status;} public void setStatus(String v){status=v;} public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getRespondedAt(){return respondedAt;} public void setRespondedAt(LocalDateTime v){respondedAt=v;}
}

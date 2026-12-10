package com.csitos.timetable.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "department_labs", uniqueConstraints = @UniqueConstraint(name = "uk_department_lab_number", columnNames = "lab_number"))
public class Lab {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "lab_name", nullable = false, length = 100) private String name;
    @Column(name = "lab_number", nullable = false, length = 40) private String number;
    @Column(nullable = false, length = 120) private String location;
    @Column(nullable = false) private int capacity;
    @Column(length = 1000) private String equipment;
    @Column(name = "supported_subjects", length = 1000) private String supportedSubjects;
    @Column(nullable = false) private boolean available = true;
    public Long getId(){return id;} public String getName(){return name;} public void setName(String v){name=v;}
    public String getNumber(){return number;} public void setNumber(String v){number=v;} public String getLocation(){return location;} public void setLocation(String v){location=v;}
    public int getCapacity(){return capacity;} public void setCapacity(int v){capacity=v;} public String getEquipment(){return equipment;} public void setEquipment(String v){equipment=v;}
    public String getSupportedSubjects(){return supportedSubjects;} public void setSupportedSubjects(String v){supportedSubjects=v;} public boolean isAvailable(){return available;} public void setAvailable(boolean v){available=v;}
}

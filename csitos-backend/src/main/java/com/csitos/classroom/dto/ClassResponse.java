package com.csitos.classroom.dto;
import com.csitos.classroom.entity.ClassSection;
public record ClassResponse(Long id,String className,Integer semester,String academicYear,Long facultyId,String facultyName,long studentCount,boolean active){ public ClassResponse(ClassSection c,long count){this(c.getId(),c.getClassName(),c.getSemester(),c.getAcademicYear(),c.getFacultyInCharge()==null?null:c.getFacultyInCharge().getId(),c.getFacultyInCharge()==null?null:c.getFacultyInCharge().getUser().getFullName(),count,c.isActive());} }

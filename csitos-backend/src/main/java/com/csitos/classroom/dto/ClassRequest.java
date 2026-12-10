package com.csitos.classroom.dto;
import jakarta.validation.constraints.*;
public record ClassRequest(@NotBlank @Size(max=30) String className,@NotNull @Min(1) @Max(8) Integer semester,@NotBlank @Pattern(regexp="\\s*\\d{4}-\\d{4}\\s*",message="Academic year must use YYYY-YYYY format") String academicYear,Long facultyId,Boolean active){}

package com.csitos.timetable.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "timetable_uploads")
public class TimetableUpload {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, length = 120)
    private String contentType;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] content;

    @Column(columnDefinition = "text")
    private String extractedText;

    @Column(nullable = false, length = 30)
    private String status = "REVIEW";

    @Column(name = "academic_year", length = 9)
    private String academicYear;

    private Integer semester;

    @Column(name = "published_by", length = 150)
    private String publishedBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(nullable = false)
    private LocalDateTime uploadedAt;

    @PrePersist
    void create() {
        uploadedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getFileName() { return fileName; }
    public void setFileName(String v) { fileName = v; }
    public String getContentType() { return contentType; }
    public void setContentType(String v) { contentType = v; }
    public byte[] getContent() { return content; }
    public void setContent(byte[] v) { content = v; }
    public String getExtractedText() { return extractedText; }
    public void setExtractedText(String v) { extractedText = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }
    public String getPublishedBy() { return publishedBy; }
    public void setPublishedBy(String publishedBy) { this.publishedBy = publishedBy; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
}

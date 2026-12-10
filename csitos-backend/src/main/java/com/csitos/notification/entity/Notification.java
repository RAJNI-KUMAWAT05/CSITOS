package com.csitos.notification.entity;

import com.csitos.user.entity.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "notifications", uniqueConstraints = @UniqueConstraint(name = "uk_notifications_event_key", columnNames = "event_key"), indexes = @Index(name = "idx_notifications_recipient_created", columnList = "recipient_id, created_at"))
public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "recipient_id", nullable = false) private User recipient;
    @Column(nullable = false, length = 80) private String category;
    @Column(nullable = false, length = 180) private String title;
    @Column(nullable = false, length = 1600) private String message;
    @Column(name = "event_key", nullable = false, length = 180) private String eventKey;
    @Column(name = "reference_type", length = 60) private String referenceType;
    @Column(name = "reference_id") private Long referenceId;
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
    @Column(name = "read_at") private LocalDateTime readAt;
    @PrePersist void created() { createdAt = LocalDateTime.now(); }
    public Long getId(){return id;} public User getRecipient(){return recipient;} public void setRecipient(User v){recipient=v;}
    public String getCategory(){return category;} public void setCategory(String v){category=v;} public String getTitle(){return title;} public void setTitle(String v){title=v;}
    public String getMessage(){return message;} public void setMessage(String v){message=v;} public String getEventKey(){return eventKey;} public void setEventKey(String v){eventKey=v;}
    public String getReferenceType(){return referenceType;} public void setReferenceType(String v){referenceType=v;} public Long getReferenceId(){return referenceId;} public void setReferenceId(Long v){referenceId=v;}
    public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getReadAt(){return readAt;} public void setReadAt(LocalDateTime v){readAt=v;}
}

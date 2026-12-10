package com.csitos.notification.dto;
import com.csitos.notification.entity.Notification;
import java.time.LocalDateTime;
public record NotificationResponse(Long id,String category,String title,String message,String referenceType,Long referenceId,LocalDateTime createdAt,boolean read) {
 public static NotificationResponse from(Notification n){return new NotificationResponse(n.getId(),n.getCategory(),n.getTitle(),n.getMessage(),n.getReferenceType(),n.getReferenceId(),n.getCreatedAt(),n.getReadAt()!=null);}
}

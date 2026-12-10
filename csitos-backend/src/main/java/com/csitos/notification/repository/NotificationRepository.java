package com.csitos.notification.repository;
import com.csitos.notification.entity.Notification;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface NotificationRepository extends JpaRepository<Notification,Long> {
 boolean existsByEventKey(String eventKey);
 long countByRecipient_IdAndReadAtIsNull(Long recipientId);
 List<Notification> findTop100ByRecipient_IdOrderByCreatedAtDesc(Long recipientId);
 List<Notification> findByRecipient_IdAndReadAtIsNull(Long recipientId);
 Optional<Notification> findByIdAndRecipient_Id(Long id,Long recipientId);
}

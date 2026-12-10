package com.csitos.notification.service;
import com.csitos.notification.entity.Notification;
import com.csitos.notification.repository.NotificationRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service public class NotificationService {
 private final NotificationRepository notifications; private final UserRepository users;
 public NotificationService(NotificationRepository notifications,UserRepository users){this.notifications=notifications;this.users=users;}
 @Transactional public boolean notifyOnce(User recipient,String category,String title,String message,String eventKey,String referenceType,Long referenceId){if(notifications.existsByEventKey(eventKey))return false;Notification n=new Notification();n.setRecipient(recipient);n.setCategory(category);n.setTitle(title);n.setMessage(message);n.setEventKey(eventKey);n.setReferenceType(referenceType);n.setReferenceId(referenceId);notifications.save(n);return true;}
 @Transactional public int notifyAdmins(String category,String title,String message,String eventKey,String referenceType,Long referenceId){List<User> admins=users.findByRoleOrderByFullNameAsc(Role.ADMIN);int sent=0;for(User admin:admins)if(notifyOnce(admin,category,title,message,eventKey+":"+admin.getId(),referenceType,referenceId))sent++;return sent;}
}

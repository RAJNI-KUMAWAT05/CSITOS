package com.csitos.notification.controller;
import com.csitos.notification.dto.NotificationResponse;
import com.csitos.notification.repository.NotificationRepository;
import com.csitos.user.repository.UserRepository;
import java.time.LocalDateTime;import java.util.*;
import org.springframework.http.HttpStatus;import org.springframework.security.core.Authentication;import org.springframework.transaction.annotation.Transactional;import org.springframework.web.bind.annotation.*;import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/notifications")
public class NotificationController {
 private final NotificationRepository notifications;private final UserRepository users;
 public NotificationController(NotificationRepository n,UserRepository u){notifications=n;users=u;}
 public record UnreadCount(long count){}
 @GetMapping @Transactional(readOnly=true) public List<NotificationResponse> list(Authentication auth){var user=users.findByEmailIgnoreCase(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));return notifications.findTop100ByRecipient_IdOrderByCreatedAtDesc(user.getId()).stream().map(NotificationResponse::from).toList();}
 @GetMapping("/unread-count") @Transactional(readOnly=true) public UnreadCount unread(Authentication auth){var user=users.findByEmailIgnoreCase(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));return new UnreadCount(notifications.countByRecipient_IdAndReadAtIsNull(user.getId()));}
 @PatchMapping("/{id}/read") @Transactional public NotificationResponse markRead(Authentication auth,@PathVariable Long id){var user=users.findByEmailIgnoreCase(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));var n=notifications.findByIdAndRecipient_Id(id,user.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));if(n.getReadAt()==null)n.setReadAt(LocalDateTime.now());return NotificationResponse.from(n);}
 @PatchMapping("/read-all") @Transactional public Map<String,Integer> markAllRead(Authentication auth){var user=users.findByEmailIgnoreCase(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));var rows=notifications.findByRecipient_IdAndReadAtIsNull(user.getId());for(var n:rows)n.setReadAt(LocalDateTime.now());return Map.of("updated",rows.size());}
}

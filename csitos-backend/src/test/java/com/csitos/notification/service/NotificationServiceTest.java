package com.csitos.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.csitos.notification.entity.Notification;
import com.csitos.notification.repository.NotificationRepository;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

class NotificationServiceTest {
 @Test void eventKeyPreventsDuplicateNotifications(){var repository=mock(NotificationRepository.class);var users=mock(UserRepository.class);var service=new NotificationService(repository,users);var user=mock(User.class);when(repository.existsByEventKey("class-reminder:19:2026-12-09")).thenReturn(false,true);
  assertTrue(service.notifyOnce(user,"CLASS_REMINDER","Title","Message","class-reminder:19:2026-12-09","TIMETABLE_ENTRY",19L));
  assertFalse(service.notifyOnce(user,"CLASS_REMINDER","Title","Message","class-reminder:19:2026-12-09","TIMETABLE_ENTRY",19L));verify(repository,times(1)).save(any(Notification.class));
 }
}

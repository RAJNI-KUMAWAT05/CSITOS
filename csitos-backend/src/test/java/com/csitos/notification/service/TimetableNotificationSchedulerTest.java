package com.csitos.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.faculty.entity.Faculty;
import com.csitos.subject.entity.Subject;
import com.csitos.timetable.entity.*;
import com.csitos.timetable.repository.*;
import com.csitos.user.entity.User;
import java.time.*;import java.util.*;
import org.junit.jupiter.api.BeforeEach;import org.junit.jupiter.api.Test;

class TimetableNotificationSchedulerTest {
 private TimetableEntryRepository entries;private SubstituteRequestRepository requests;private FacultyAvailabilityRepository availability;private NotificationService notifications;private TimetableNotificationScheduler scheduler;
 @BeforeEach void setup(){entries=mock(TimetableEntryRepository.class);requests=mock(SubstituteRequestRepository.class);availability=mock(FacultyAvailabilityRepository.class);notifications=mock(NotificationService.class);scheduler=new TimetableNotificationScheduler(entries,requests,availability,notifications,"Asia/Kolkata",30,15);}
 @Test void reminderUsesOneStableKeyPerEntryAndDate(){var entry=mock(TimetableEntry.class);var faculty=mock(Faculty.class);var user=mock(User.class);var subject=mock(Subject.class);var section=mock(ClassSection.class);LocalDate today=LocalDate.now(ZoneId.of("Asia/Kolkata"));LocalTime start=LocalTime.now(ZoneId.of("Asia/Kolkata")).plusMinutes(5).withSecond(0).withNano(0);when(entry.isPublished()).thenReturn(true);when(entry.getDayOfWeek()).thenReturn(today.getDayOfWeek());when(entry.getStartTime()).thenReturn(start);when(entry.getEndTime()).thenReturn(start.plusMinutes(60));when(entry.getFaculty()).thenReturn(faculty);when(faculty.getUser()).thenReturn(user);when(entry.getSubject()).thenReturn(subject);when(subject.getSubjectName()).thenReturn("Subject X");when(entry.getClassSection()).thenReturn(section);when(section.getClassName()).thenReturn("CS-A");when(entry.getRoom()).thenReturn("Room 1");when(entry.getId()).thenReturn(19L);when(entries.findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc()).thenReturn(List.of(entry));
  scheduler.notifyUpcomingClasses();scheduler.notifyUpcomingClasses();String expected="class-reminder:19:"+today;verify(notifications,times(2)).notifyOnce(eq(user),eq("CLASS_REMINDER"),eq("Your next class is approaching."),contains("Subject X"),eq(expected),eq("TIMETABLE_ENTRY"),eq(19L));
 }
 @Test void timedOutRequestRemainsUnconfirmedAndNotifiesOriginalAndAdmin(){var request=mock(SubstituteRequest.class);var entry=mock(TimetableEntry.class);var subject=mock(Subject.class);var section=mock(ClassSection.class);var original=mock(Faculty.class);var originalUser=mock(User.class);var state=mock(FacultyAvailabilityResponse.class);LocalDate date=LocalDate.now();when(request.getId()).thenReturn(8L);when(request.getTimetableEntry()).thenReturn(entry);when(request.getClassDate()).thenReturn(date);when(request.getOriginalFaculty()).thenReturn(original);when(original.getUser()).thenReturn(originalUser);when(entry.getId()).thenReturn(3L);when(entry.getSubject()).thenReturn(subject);when(subject.getSubjectName()).thenReturn("Subject Y");when(entry.getClassSection()).thenReturn(section);when(section.getClassName()).thenReturn("CS-B");when(entry.getStartTime()).thenReturn(LocalTime.of(11,0));when(entry.getEndTime()).thenReturn(LocalTime.of(12,0));when(requests.findByStatusAndCreatedAtBefore(eq("PENDING"),any())).thenReturn(List.of(request));when(availability.findByTimetableEntry_IdAndClassDate(3L,date)).thenReturn(Optional.of(state));
  scheduler.expireSubstituteRequests();verify(request).setStatus("TIMED_OUT");verify(request).setRespondedAt(any());verify(state).setStatus("SUBSTITUTE_TIMED_OUT");verify(state).setConfirmedFaculty(null);verify(notifications).notifyOnce(eq(originalUser),eq("SUBSTITUTE_TIMEOUT"),anyString(),anyString(),eq("sub-timeout-original:8"),eq("SUBSTITUTE_REQUEST"),eq(8L));verify(notifications).notifyAdmins(eq("SUBSTITUTE_TIMEOUT"),anyString(),anyString(),eq("sub-timeout-admin:8"),eq("SUBSTITUTE_REQUEST"),eq(8L));
 }
}

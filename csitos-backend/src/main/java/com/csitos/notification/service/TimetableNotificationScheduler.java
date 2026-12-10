package com.csitos.notification.service;

import com.csitos.timetable.entity.SubstituteRequest;
import com.csitos.timetable.repository.FacultyAvailabilityRepository;
import com.csitos.timetable.repository.SubstituteRequestRepository;
import com.csitos.timetable.repository.TimetableEntryRepository;
import com.csitos.user.entity.User;
import java.time.*;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class TimetableNotificationScheduler {
    private final TimetableEntryRepository entries;
    private final SubstituteRequestRepository requests;
    private final FacultyAvailabilityRepository availability;
    private final NotificationService notifications;
    private final ZoneId zone;
    private final Clock clock;
    private final int leadMinutes;
    private final int timeoutMinutes;

    public TimetableNotificationScheduler(TimetableEntryRepository entries, SubstituteRequestRepository requests,
            FacultyAvailabilityRepository availability, NotificationService notifications,
            @Value("${app.time-zone:Asia/Kolkata}") String timeZone,
            @Value("${app.timetable.notification-lead-minutes:30}") int leadMinutes,
            @Value("${app.timetable.substitute-timeout-minutes:15}") int timeoutMinutes) {
        this.entries=entries; this.requests=requests; this.availability=availability; this.notifications=notifications;
        this.zone=ZoneId.of(timeZone); this.clock=Clock.system(zone); this.leadMinutes=Math.max(1,leadMinutes); this.timeoutMinutes=Math.max(1,timeoutMinutes);
    }

    @Scheduled(fixedDelayString="${app.timetable.notification-scan-delay-ms:30000}")
    @Transactional
    public void scan() {
        notifyUpcomingClasses();
        expireSubstituteRequests();
    }

    @Transactional
    public void notifyUpcomingClasses() {
        ZonedDateTime now=ZonedDateTime.now(clock); LocalDate date=now.toLocalDate();
        entries.findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc().stream()
            .filter(e->e.isPublished() && e.getDayOfWeek()==date.getDayOfWeek())
            .forEach(e->{
                ZonedDateTime start=date.atTime(e.getStartTime()).atZone(zone);
                long minutes=Duration.between(now,start).toMinutes();
                if(!start.isAfter(now) || minutes>leadMinutes || e.getFaculty().getUser()==null) return;
                long duration=Duration.between(e.getStartTime(),e.getEndTime()).toMinutes();
                String message=String.format(Locale.ROOT,"%s · %s · %s %s–%s · %s · %d minutes",
                    e.getSubject().getSubjectName(),e.getClassSection().getClassName(),date,e.getStartTime(),e.getEndTime(),e.getRoom(),duration);
                notifications.notifyOnce(e.getFaculty().getUser(),"CLASS_REMINDER","Your next class is approaching.",message,
                    "class-reminder:"+e.getId()+":"+date,"TIMETABLE_ENTRY",e.getId());
            });
    }

    @Transactional
    public void expireSubstituteRequests() {
        // SubstituteRequest timestamps are LocalDateTime values created by the entity callback.
        // Use the same JVM-local clock for age comparisons; the schedule scan itself uses the department zone.
        LocalDateTime localNow=LocalDateTime.now();
        LocalDateTime cutoff=localNow.minusMinutes(timeoutMinutes);
        for(SubstituteRequest request:requests.findByStatusAndCreatedAtBefore("PENDING",cutoff)) {
            request.setStatus("TIMED_OUT"); request.setRespondedAt(localNow); requests.save(request);
            var entry=request.getTimetableEntry();
            availability.findByTimetableEntry_IdAndClassDate(entry.getId(),request.getClassDate()).ifPresent(a->{a.setStatus("SUBSTITUTE_TIMED_OUT");a.setConfirmedFaculty(null);availability.save(a);});
            String details=entry.getSubject().getSubjectName()+" · "+entry.getClassSection().getClassName()+" · "+request.getClassDate()+" "+entry.getStartTime()+"–"+entry.getEndTime();
            User original=request.getOriginalFaculty().getUser();
            notifications.notifyOnce(original,"SUBSTITUTE_TIMEOUT","Substitute request timed out",details+". The class still needs a confirmed faculty member.","sub-timeout-original:"+request.getId(),"SUBSTITUTE_REQUEST",request.getId());
            notifications.notifyAdmins("SUBSTITUTE_TIMEOUT","Substitute request timed out",details+". Assign another substitute.","sub-timeout-admin:"+request.getId(),"SUBSTITUTE_REQUEST",request.getId());
        }
    }
}

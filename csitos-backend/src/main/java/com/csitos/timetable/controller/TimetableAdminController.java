package com.csitos.timetable.controller;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.notification.service.NotificationService;
import com.csitos.timetable.entity.*;
import com.csitos.timetable.repository.*;
import java.time.*;import java.util.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.http.*;import org.springframework.transaction.annotation.Transactional;import org.springframework.web.bind.annotation.*;import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/timetable/admin")
public class TimetableAdminController {
 private final TimetableEntryRepository entries;
 private final FacultyAvailabilityRepository availability;
 private final SubstituteRequestRepository requests;
 private final FacultyRepository faculty;
 private final NotificationService notifications;
 private final ZoneId zone;

 public TimetableAdminController(TimetableEntryRepository e,FacultyAvailabilityRepository a,SubstituteRequestRepository r,FacultyRepository f,NotificationService n,@Value("${app.time-zone:Asia/Kolkata}")String zone){
  entries=e;availability=a;requests=r;faculty=f;notifications=n;this.zone=ZoneId.of(zone);
 }

 public record ReassignRequest(Long substituteFacultyId,String reason){}
 public record DirectAssignRequest(Long entryId,LocalDate classDate,Long substituteFacultyId,String reason){}

 @GetMapping("/summary") @Transactional(readOnly=true)
 public Map<String,Object> summary(){
  LocalDate today=LocalDate.now(zone);
  LocalTime now=LocalTime.now(zone);
  var pendingConfirmations=entries.findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc().stream()
   .filter(TimetableEntry::isPublished)
   .filter(e->e.getDayOfWeek()==today.getDayOfWeek()&&e.getStartTime().isAfter(now))
   .filter(e->availability.findByTimetableEntry_IdAndClassDate(e.getId(),today)
    .map(a->!List.of("CONFIRMED","SUBSTITUTE_CONFIRMED").contains(a.getStatus()))
    .orElse(true))
   .map(e->Map.<String,Object>of("entryId",e.getId(),"className",e.getClassSection().getClassName(),"subject",e.getSubject().getSubjectName(),"faculty",e.getFaculty().getUser().getFullName(),"date",today,"startTime",e.getStartTime()))
   .toList();
  var outstanding=requests.findByStatusInOrderByCreatedAtDesc(List.of("PENDING","REJECTED","TIMED_OUT"));
  var pending=outstanding.stream().filter(r->r.getStatus().equals("PENDING")).toList();
  Set<String> activeSlotKeys=new HashSet<>();
  for(var p:pending){activeSlotKeys.add(p.getTimetableEntry().getId()+":"+p.getClassDate());}
  var rejected=outstanding.stream()
   .filter(r->r.getStatus().equals("REJECTED")&&!activeSlotKeys.contains(r.getTimetableEntry().getId()+":"+r.getClassDate()))
   .toList();
  var timedOut=outstanding.stream()
   .filter(r->r.getStatus().equals("TIMED_OUT")&&!activeSlotKeys.contains(r.getTimetableEntry().getId()+":"+r.getClassDate()))
   .toList();
  var unresolved=outstanding.stream()
   .filter(r->!r.getStatus().equals("PENDING")&&!activeSlotKeys.contains(r.getTimetableEntry().getId()+":"+r.getClassDate()))
   .map(r->Map.<String,Object>of("requestId",r.getId(),"entryId",r.getTimetableEntry().getId(),"classDate",r.getClassDate(),"className",r.getTimetableEntry().getClassSection().getClassName(),"subject",r.getTimetableEntry().getSubject().getSubjectName(),"originalFaculty",r.getOriginalFaculty().getUser().getFullName(),"substitute",r.getSubstituteFaculty().getUser().getFullName(),"status",r.getStatus()))
   .toList();
  Map<String,Object> result=new LinkedHashMap<>();
  result.put("pendingFacultyConfirmations",pendingConfirmations);
  result.put("pendingSubstituteRequests",pending.stream().map(this::requestView).toList());
  result.put("rejectedRequests",rejected.stream().map(this::requestView).toList());
  result.put("timedOutRequests",timedOut.stream().map(this::requestView).toList());
  result.put("unresolvedAssignments",unresolved);
  return result;
 }

 @PostMapping("/substitutions/{requestId}/reassign") @Transactional
 public Map<String,Object> reassign(@PathVariable Long requestId,@RequestBody ReassignRequest body){
  if(body.substituteFacultyId()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Substitute faculty is required");
  var old=requests.findById(requestId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Substitute request not found"));
  if(!List.of("REJECTED","TIMED_OUT","PENDING").contains(old.getStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only unresolved or failed requests can be reassigned");
  var candidate=faculty.findById(body.substituteFacultyId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Faculty not found"));
  var entry=old.getTimetableEntry();
  if(candidate.getId().equals(old.getOriginalFaculty().getId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a different faculty member");
  if(hasFacultyConflict(candidate.getId(),entry.getAcademicYear(),old.getClassDate(),entry.getStartTime(),entry.getEndTime(),entry.getId()))
   throw new ResponseStatusException(HttpStatus.CONFLICT,"Selected faculty has an overlapping class");
  markPriorRequestsReassigned(entry.getId(),old.getClassDate());
  var next=new SubstituteRequest();
  next.setTimetableEntry(entry);
  next.setClassDate(old.getClassDate());
  next.setOriginalFaculty(old.getOriginalFaculty());
  next.setSubstituteFaculty(candidate);
  next.setReason(body.reason());
  next=requests.save(next);
  var response=availability.findByTimetableEntry_IdAndClassDate(entry.getId(),old.getClassDate()).orElseGet(()->{
   var created=new FacultyAvailabilityResponse();
   created.setTimetableEntry(entry);
   created.setClassDate(old.getClassDate());
   return created;
  });
  response.setStatus("SUBSTITUTE_PENDING");
  response.setConfirmedFaculty(null);
  availability.save(response);
  String detail=entry.getSubject().getSubjectName()+" · "+entry.getClassSection().getClassName()+" · "+old.getClassDate()+" "+entry.getStartTime()+"–"+entry.getEndTime()+" · "+entry.getRoom();
  notifications.notifyOnce(candidate.getUser(),"SUBSTITUTE_REQUEST","Substitute teaching request",detail,"sub-request:"+next.getId()+":"+candidate.getId(),"SUBSTITUTE_REQUEST",next.getId());
  notifications.notifyOnce(old.getOriginalFaculty().getUser(),"SUBSTITUTE_ASSIGNED","Admin assigned a new substitute request",detail+" reassigned to "+candidate.getUser().getFullName()+" (awaiting response).","sub-reassigned-orig:"+next.getId(),"SUBSTITUTE_REQUEST",next.getId());
  return Map.of("requestId",next.getId(),"status",next.getStatus(),"message","New substitute request sent; the substitute is not confirmed until accepted.");
 }

 private Map<String,Object> requestView(SubstituteRequest r){
  var e=r.getTimetableEntry();
  Map<String,Object> m=new LinkedHashMap<>();
  m.put("requestId",r.getId());
  m.put("entryId",e.getId());
  m.put("classDate",r.getClassDate());
  m.put("className",e.getClassSection().getClassName());
  m.put("subject",e.getSubject().getSubjectName());
  m.put("startTime",e.getStartTime());
  m.put("endTime",e.getEndTime());
  m.put("room",e.getRoom());
  m.put("originalFaculty",r.getOriginalFaculty().getUser().getFullName());
  m.put("substituteFaculty",r.getSubstituteFaculty().getUser().getFullName());
  m.put("reason",r.getReason());
  m.put("status",r.getStatus());
  m.put("createdAt",r.getCreatedAt());
  return m;
 }

 @PostMapping("/assignments/substitute") @Transactional
 public Map<String,Object> assignUnresolved(@RequestBody DirectAssignRequest body){
  if(body.entryId()==null||body.classDate()==null||body.substituteFacultyId()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Class, date, and substitute are required");
  var entry=entries.findWithDetailsById(body.entryId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Class not found"));
  if(!entry.isPublished()||entry.getDayOfWeek()!=body.classDate().getDayOfWeek())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"The class is not scheduled for the selected date");
  var candidate=faculty.findById(body.substituteFacultyId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Faculty not found"));
  if(candidate.getId().equals(entry.getFaculty().getId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a different faculty member");
  if(hasFacultyConflict(candidate.getId(),entry.getAcademicYear(),body.classDate(),entry.getStartTime(),entry.getEndTime(),entry.getId()))
   throw new ResponseStatusException(HttpStatus.CONFLICT,"Selected faculty has an overlapping class");
  var state=availability.findByTimetableEntry_IdAndClassDate(entry.getId(),body.classDate()).orElseGet(FacultyAvailabilityResponse::new);
  if(List.of("CONFIRMED","SUBSTITUTE_CONFIRMED").contains(state.getStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"This class already has a confirmed faculty member");
  markPriorRequestsReassigned(entry.getId(),body.classDate());
  state.setTimetableEntry(entry);
  state.setClassDate(body.classDate());
  state.setStatus("SUBSTITUTE_PENDING");
  state.setConfirmedFaculty(null);
  availability.save(state);
  var request=new SubstituteRequest();
  request.setTimetableEntry(entry);
  request.setClassDate(body.classDate());
  request.setOriginalFaculty(entry.getFaculty());
  request.setSubstituteFaculty(candidate);
  request.setReason(body.reason());
  request=requests.save(request);
  String detail=entry.getSubject().getSubjectName()+" · "+entry.getClassSection().getClassName()+" · "+body.classDate()+" "+entry.getStartTime()+"–"+entry.getEndTime()+" · "+entry.getRoom();
  notifications.notifyOnce(candidate.getUser(),"SUBSTITUTE_REQUEST","Substitute teaching request",detail,"sub-request:"+request.getId()+":"+candidate.getId(),"SUBSTITUTE_REQUEST",request.getId());
  notifications.notifyOnce(entry.getFaculty().getUser(),"SUBSTITUTE_ASSIGNED","Substitute request assigned by admin",detail+" assigned to "+candidate.getUser().getFullName()+" (awaiting response).","sub-assigned-orig:"+request.getId(),"SUBSTITUTE_REQUEST",request.getId());
  return Map.of("requestId",request.getId(),"status",request.getStatus(),"message","Request sent. The substitute is not confirmed until they accept.");
 }

 private void markPriorRequestsReassigned(Long entryId,LocalDate classDate){
  LocalDateTime now=LocalDateTime.now();
  for(var prior:requests.findByTimetableEntry_IdAndClassDate(entryId,classDate)){
   if(List.of("PENDING","REJECTED","TIMED_OUT").contains(prior.getStatus())){
    prior.setStatus("REASSIGNED");
    if(prior.getRespondedAt()==null)prior.setRespondedAt(now);
   }
  }
 }

 private boolean hasFacultyConflict(Long facultyId,String academicYear,LocalDate classDate,LocalTime startTime,LocalTime endTime,Long excludeEntryId){
  boolean scheduledClash=entries.findOverlappingEntries(academicYear,classDate.getDayOfWeek(),startTime,endTime,excludeEntryId).stream()
   .filter(TimetableEntry::isPublished)
   .anyMatch(e->e.getFaculty().getId().equals(facultyId));
  if(scheduledClash)return true;
  return requests.findBySubstituteFaculty_IdAndClassDateAndStatus(facultyId,classDate,"ACCEPTED").stream()
   .map(SubstituteRequest::getTimetableEntry)
   .anyMatch(e->!e.getId().equals(excludeEntryId)&&e.getStartTime().isBefore(endTime)&&e.getEndTime().isAfter(startTime));
 }
}

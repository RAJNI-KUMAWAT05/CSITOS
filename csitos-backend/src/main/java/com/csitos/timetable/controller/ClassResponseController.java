package com.csitos.timetable.controller;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.student.repository.StudentRepository;
import com.csitos.timetable.entity.*;
import com.csitos.timetable.repository.*;
import com.csitos.notification.service.NotificationService;
import java.time.*;import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;import org.springframework.security.core.Authentication;import org.springframework.transaction.annotation.Transactional;import org.springframework.web.bind.annotation.*;import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/timetable")
public class ClassResponseController {
 private final TimetableEntryRepository entries;
 private final FacultyRepository faculties;
 private final FacultyAvailabilityRepository availability;
 private final SubstituteRequestRepository requests;
 private final StudentClassAssignmentRepository assignments;
 private final StudentRepository students;
 private final NotificationService notifications;
 private final ZoneId zone;

 public ClassResponseController(TimetableEntryRepository e,FacultyRepository f,FacultyAvailabilityRepository a,SubstituteRequestRepository r,StudentClassAssignmentRepository s,StudentRepository students,NotificationService notifications,@Value("${app.time-zone:Asia/Kolkata}") String timeZone){
  entries=e;faculties=f;availability=a;requests=r;assignments=s;this.students=students;this.notifications=notifications;this.zone=ZoneId.of(timeZone);
 }

 public record ResponseRequest(LocalDate classDate,Long substituteFacultyId,String reason){}
 public record Decision(boolean accepted){}

 private Map<String,Object> response(TimetableEntry e,LocalDate date,FacultyAvailabilityResponse a){
  var confirmed=a==null?null:a.getConfirmedFaculty();
  Map<String,Object> m=new LinkedHashMap<>();
  m.put("entryId",e.getId());
  m.put("date",date);
  m.put("subject",e.getSubject().getSubjectName());
  m.put("className",e.getClassSection().getClassName());
  m.put("startTime",e.getStartTime());
  m.put("endTime",e.getEndTime());
  m.put("room",e.getRoom());
  m.put("originalFaculty",e.getFaculty().getUser().getFullName());
  m.put("confirmedFaculty",confirmed==null?null:confirmed.getUser().getFullName());
  m.put("status",a==null?"PENDING":a.getStatus());
  return m;
 }

 @GetMapping("/availability/mine") @Transactional(readOnly=true)
 public List<Map<String,Object>> facultyClasses(Authentication auth,@RequestParam(required=false) LocalDate date){
  LocalDate d=date==null?LocalDate.now(zone):date;
  var day=d.getDayOfWeek();
  return entries.findByFaculty_User_EmailIgnoreCaseOrderByAcademicYearDescDayOfWeekAscStartTimeAsc(auth.getName()).stream()
   .filter(TimetableEntry::isPublished)
   .filter(e->e.getDayOfWeek()==day)
   .map(e->response(e,d,availability.findByTimetableEntry_IdAndClassDate(e.getId(),d).orElse(null)))
   .toList();
 }

 @PostMapping("/{entryId}/availability") @Transactional
 public Map<String,Object> respond(Authentication auth,@PathVariable Long entryId,@RequestBody ResponseRequest body){
  if(body.classDate()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Class date is required");
  LocalDate d=body.classDate();
  var e=entries.findWithDetailsById(entryId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Class not found"));
  if(!e.isPublished())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Only published timetable classes can be confirmed");
  var original=faculties.findByUser_EmailIgnoreCase(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN));
  if(!e.getFaculty().getId().equals(original.getId()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the assigned faculty can respond");
  if(e.getDayOfWeek()!=d.getDayOfWeek())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Date does not match the scheduled day");
  var a=availability.findByTimetableEntry_IdAndClassDate(entryId,d).orElseGet(FacultyAvailabilityResponse::new);
  if("SUBSTITUTE_PENDING".equals(a.getStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"A substitute request is already awaiting a response");
  a.setTimetableEntry(e);
  a.setClassDate(d);
  if(body.substituteFacultyId()==null){
   a.setStatus("CONFIRMED");
   a.setConfirmedFaculty(original);
  }else{
   var candidate=faculties.findById(body.substituteFacultyId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Substitute faculty not found"));
   if(candidate.getId().equals(original.getId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose a different substitute faculty");
   if(hasFacultyConflict(candidate.getId(),e.getAcademicYear(),d,e.getStartTime(),e.getEndTime(),e.getId()))
    throw new ResponseStatusException(HttpStatus.CONFLICT,"Selected faculty has an overlapping class");
   a.setStatus("SUBSTITUTE_PENDING");
   a.setConfirmedFaculty(null);
   availability.save(a);
   var req=new SubstituteRequest();
   req.setTimetableEntry(e);
   req.setClassDate(d);
   req.setOriginalFaculty(original);
   req.setSubstituteFaculty(candidate);
   req.setReason(body.reason());
   req=requests.save(req);
   String detail=e.getSubject().getSubjectName()+" · "+e.getClassSection().getClassName()+" · "+d+" "+e.getStartTime()+"–"+e.getEndTime()+" · "+e.getRoom();
   notifications.notifyOnce(candidate.getUser(),"SUBSTITUTE_REQUEST","Substitute teaching request",detail,"sub-request:"+req.getId()+":"+candidate.getId(),"SUBSTITUTE_REQUEST",req.getId());
   notifications.notifyAdmins("FACULTY_UNAVAILABLE","Faculty unavailable for a class",detail+". A substitute response is pending.","faculty-unavailable:"+req.getId(),"SUBSTITUTE_REQUEST",req.getId());
   return response(e,d,a);
  }
  availability.save(a);
  return response(e,d,a);
 }

 @GetMapping("/substitutions/mine") @Transactional(readOnly=true)
 public List<Map<String,Object>> requests(Authentication auth){
  return requests.findBySubstituteFaculty_User_EmailIgnoreCaseOrderByCreatedAtDesc(auth.getName()).stream().map(r->{
   Map<String,Object> m=response(r.getTimetableEntry(),r.getClassDate(),availability.findByTimetableEntry_IdAndClassDate(r.getTimetableEntry().getId(),r.getClassDate()).orElse(null));
   m.put("requestId",r.getId());
   m.put("reason",r.getReason());
   m.put("requestStatus",r.getStatus());
   m.put("requester",r.getOriginalFaculty().getUser().getFullName());
   return m;
  }).toList();
 }

 @GetMapping("/substitutions/candidates") @Transactional(readOnly=true)
 public List<Map<String,Object>> candidates(Authentication auth,@RequestParam Long entryId,@RequestParam LocalDate classDate){
  var entry=entries.findWithDetailsById(entryId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  if(!entry.getFaculty().getUser().getEmail().equalsIgnoreCase(auth.getName()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  return faculties.findAllByOrderByEmployeeIdAsc().stream()
   .filter(f->!f.getId().equals(entry.getFaculty().getId()))
   .filter(f->!hasFacultyConflict(f.getId(),entry.getAcademicYear(),classDate,entry.getStartTime(),entry.getEndTime(),entry.getId()))
   .map(f->Map.<String,Object>of("id",f.getId(),"name",f.getUser().getFullName(),"specialization",Objects.requireNonNullElse(f.getSpecialization(),"")))
   .toList();
 }

 @GetMapping("/substitutions") @Transactional(readOnly=true)
 public List<Map<String,Object>> adminRequests(){
  return requests.findAll().stream().map(r->{
   Map<String,Object> m=response(r.getTimetableEntry(),r.getClassDate(),availability.findByTimetableEntry_IdAndClassDate(r.getTimetableEntry().getId(),r.getClassDate()).orElse(null));
   m.put("requestId",r.getId());
   m.put("reason",r.getReason());
   m.put("requestStatus",r.getStatus());
   m.put("requester",r.getOriginalFaculty().getUser().getFullName());
   m.put("substitute",r.getSubstituteFaculty().getUser().getFullName());
   return m;
  }).toList();
 }

 @PutMapping("/substitutions/{id}/decision") @Transactional
 public Map<String,Object> decide(Authentication auth,@PathVariable Long id,@RequestBody Decision decision){
  var r=requests.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Request not found"));
  if(!r.getSubstituteFaculty().getUser().getEmail().equalsIgnoreCase(auth.getName()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the selected substitute may respond");
  if(!r.getStatus().equals("PENDING"))throw new ResponseStatusException(HttpStatus.CONFLICT,"Request already answered");
  r.setStatus(decision.accepted()?"ACCEPTED":"REJECTED");
  r.setRespondedAt(LocalDateTime.now());
  var e=r.getTimetableEntry();
  var a=availability.findByTimetableEntry_IdAndClassDate(e.getId(),r.getClassDate()).orElseGet(()->{
   var created=new FacultyAvailabilityResponse();
   created.setTimetableEntry(e);
   created.setClassDate(r.getClassDate());
   return created;
  });
  if(decision.accepted()){
   a.setStatus("SUBSTITUTE_CONFIRMED");
   a.setConfirmedFaculty(r.getSubstituteFaculty());
   String acceptedDetails=e.getSubject().getSubjectName()+" · "+e.getClassSection().getClassName()+" · "+r.getClassDate()+" "+e.getStartTime()+"–"+e.getEndTime()+" · Confirmed: "+r.getSubstituteFaculty().getUser().getFullName();
   notifications.notifyOnce(r.getOriginalFaculty().getUser(),"SUBSTITUTE_ACCEPTED","Substitute accepted the class",acceptedDetails,"sub-accepted-original:"+r.getId(),"SUBSTITUTE_REQUEST",r.getId());
   notifications.notifyAdmins("SUBSTITUTE_ACCEPTED","Substitute confirmed for class",acceptedDetails,"sub-accepted-admin:"+r.getId(),"SUBSTITUTE_REQUEST",r.getId());
  }else{
   a.setStatus("SUBSTITUTE_REJECTED");
   a.setConfirmedFaculty(null);
   String details=e.getSubject().getSubjectName()+" · "+e.getClassSection().getClassName()+" · "+r.getClassDate()+" "+e.getStartTime()+"–"+e.getEndTime();
   notifications.notifyOnce(r.getOriginalFaculty().getUser(),"SUBSTITUTE_REJECTED","Substitute rejected the request",details+". This class still needs a confirmed faculty member.","sub-rejected-original:"+r.getId(),"SUBSTITUTE_REQUEST",r.getId());
   notifications.notifyAdmins("SUBSTITUTE_REJECTED","Substitute request rejected",details+". Reassign this class.","sub-rejected-admin:"+r.getId(),"SUBSTITUTE_REQUEST",r.getId());
  }
  availability.save(a);
  Map<String,Object> m=response(e,r.getClassDate(),a);
  m.put("requestStatus",r.getStatus());
  return m;
 }

 @GetMapping("/students/me/updates") @Transactional(readOnly=true)
 public List<Map<String,Object>> studentUpdates(Authentication auth,@RequestParam(required=false) LocalDate date){
  var student=students.findByUser_Email(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Student profile not found"));
  String year=student.getAcademicYear();
  var a=assignments.findByStudent_IdAndAcademicYearAndActiveTrue(student.getId(),year).orElse(null);
  if(a==null)return List.of();
  LocalDate d=date==null?LocalDate.now(zone):date;
  Long classId=a.getClassSection().getId();
  Integer semester=student.getSemester();
  return entries.findByClassSection_IdOrderByAcademicYearDescDayOfWeekAscStartTimeAsc(classId).stream()
   .filter(TimetableEntry::isPublished)
   .filter(e->e.getAcademicYear().equalsIgnoreCase(year)&&e.getDayOfWeek()==d.getDayOfWeek())
   .filter(e->semester==null||e.getSemester().equals(semester))
   .map(e->response(e,d,availability.findByTimetableEntry_IdAndClassDate(e.getId(),d).orElse(null)))
   .toList();
 }

 private boolean hasFacultyConflict(Long facultyId,String academicYear,LocalDate classDate,LocalTime startTime,LocalTime endTime,Long excludeEntryId){
  boolean scheduledClash=entries.findOverlappingEntries(academicYear,classDate.getDayOfWeek(),startTime,endTime,excludeEntryId).stream()
   .filter(TimetableEntry::isPublished)
   .anyMatch(x->x.getFaculty().getId().equals(facultyId));
  if(scheduledClash)return true;
  return requests.findBySubstituteFaculty_IdAndClassDateAndStatus(facultyId,classDate,"ACCEPTED").stream()
   .map(SubstituteRequest::getTimetableEntry)
   .anyMatch(x->!x.getId().equals(excludeEntryId)&&x.getStartTime().isBefore(endTime)&&x.getEndTime().isAfter(startTime));
 }
}

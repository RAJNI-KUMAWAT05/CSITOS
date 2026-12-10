package com.csitos.assistant.service;

import com.csitos.assessment.entity.StudentMarks;
import com.csitos.assessment.repository.StudentMarksRepository;
import com.csitos.attendance.entity.AttendanceRecord;
import com.csitos.attendance.entity.AttendanceSession;
import com.csitos.attendance.entity.AttendanceStatus;
import com.csitos.attendance.repository.AttendanceRecordRepository;
import com.csitos.attendance.repository.AttendanceSessionRepository;
import com.csitos.assistant.dto.AssistantChatRequest;
import com.csitos.assistant.dto.AssistantChatResponse;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.repository.ClassSectionRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.timetable.dto.TimetableEntryResponse;
import com.csitos.timetable.service.TimetableService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SmartAssistantService {

    private static final ZoneId PORTAL_ZONE = ZoneId.of("Asia/Kolkata");

    private enum Intent {
        GREETING,
        ACKNOWLEDGEMENT,
        THANKS,
        AFFIRMATIVE,
        NEGATIVE,
        MUTATION,
        HELP,
        FOLLOW_UP_TIME,
        FOLLOW_UP_LABS,
        FOLLOW_UP_EXPAND,
        LABS,
        TIMETABLE,
        ATTENDANCE,
        MARKS,
        SUBJECTS,
        STUDENTS,
        FACULTY,
        CLASSES,
        OVERVIEW,
        UNAUTHORIZED_SCOPE,
        UNKNOWN
    }

    private final StudentRepository studentRepository;
    private final FacultyRepository facultyRepository;
    private final SubjectRepository subjectRepository;
    private final ClassSectionRepository classSectionRepository;
    private final FacultySubjectRepository facultySubjectRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final StudentMarksRepository studentMarksRepository;
    private final TimetableService timetableService;
    private final HttpClient httpClient;

    @Value("${app.ai.gemini-api-key:}")
    private String geminiApiKey;

    @Value("${app.ai.openai-api-key:}")
    private String openaiApiKey;

    public SmartAssistantService(
            StudentRepository studentRepository,
            FacultyRepository facultyRepository,
            SubjectRepository subjectRepository,
            ClassSectionRepository classSectionRepository,
            FacultySubjectRepository facultySubjectRepository,
            AttendanceSessionRepository attendanceSessionRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            StudentMarksRepository studentMarksRepository,
            TimetableService timetableService
    ) {
        this.studentRepository = studentRepository;
        this.facultyRepository = facultyRepository;
        this.subjectRepository = subjectRepository;
        this.classSectionRepository = classSectionRepository;
        this.facultySubjectRepository = facultySubjectRepository;
        this.attendanceSessionRepository = attendanceSessionRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.studentMarksRepository = studentMarksRepository;
        this.timetableService = timetableService;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public List<String> suggestionsFor(Authentication auth) {
        String role = extractRole(auth);
        return switch (role) {
            case "ADMIN" -> List.of(
                    "Show department overview",
                    "Show all timetable and lab allocations",
                    "List active classes and subjects",
                    "How many students and faculty are registered?"
            );
            case "FACULTY" -> List.of(
                    "Show my timetable",
                    "What about tomorrow?",
                    "What are my assigned subjects?",
                    "Summarize my attendance sessions"
            );
            default -> List.of(
                    "Show my timetable",
                    "What about tomorrow?",
                    "Show my subjects",
                    "Explain my attendance"
            );
        };
    }

    @Transactional(readOnly = true)
    public AssistantChatResponse chat(Authentication auth, AssistantChatRequest request) {
        String role = extractRole(auth);
        String email = auth.getName();
        String rawMessage = request.message().trim();
        String normalized = normalizeMessage(rawMessage);
        List<String> suggestions = suggestionsFor(auth);
        List<AssistantChatRequest.ChatTurn> history = request.history();

        Intent intent = classifyIntent(role, normalized, history);

        if (intent == Intent.MUTATION) {
            return new AssistantChatResponse(
                    "I have read-only access to CSITOS records and cannot create, modify, or delete academic data. Please use the portal pages with your authorized account.",
                    role, "DB_GROUNDED", List.of("rbac_policy"), suggestions);
        }

        if (intent == Intent.UNAUTHORIZED_SCOPE) {
            return new AssistantChatResponse(
                    "You do not have permission to view other users' or restricted department records. I can only share information authorized for your " + role + " account.",
                    role, "DB_GROUNDED", List.of("rbac_policy"), suggestions);
        }

        String conversational = respondConversational(intent, normalized, role, email, history);
        if (conversational != null) {
            return new AssistantChatResponse(
                    conversational, role, "DB_GROUNDED", List.of("conversation_context"), suggestions);
        }

        List<String> sources = new ArrayList<>();
        String selectiveData = retrieveSelectiveData(intent, normalized, role, email, history, sources);

        if (hasConfiguredLlm() && intent != Intent.UNKNOWN) {
            String llmReply = tryGenerateWithLlm(role, rawMessage, selectiveData, history);
            if (llmReply != null && !llmReply.isBlank()) {
                return new AssistantChatResponse(llmReply.trim(), role, "LLM+DB", sources, suggestions);
            }
        }

        return new AssistantChatResponse(selectiveData, role, "DB_GROUNDED", sources, suggestions);
    }

    private String extractRole(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .findFirst()
                .orElse("STUDENT");
    }

    private String normalizeMessage(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[!.,?]+$", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (lower.matches("^ok+$") || lower.matches("^ok+a+y+$")) return "ok";
        if (lower.matches("^h+i+$")) return "hi";
        if (lower.matches("^h+e+l+o+$")) return "hello";
        if (lower.matches("^h+m+$")) return "hmm";
        if (lower.matches("^y+e+s+$")) return "yes";
        if (lower.matches("^n+o+$")) return "no";
        return lower;
    }

    private Intent classifyIntent(String role, String norm, List<AssistantChatRequest.ChatTurn> history) {
        if (norm.matches(".*\\b(delete|remove|drop|truncate|update|edit|modify|create|insert|reset|change password)\\b.*")) {
            return Intent.MUTATION;
        }
        if (norm.matches("^(hi|hello|hey|good morning|good afternoon|good evening|morning|evening)$")) {
            return Intent.GREETING;
        }
        if (norm.matches("^(thanks|thank you|thx|ty|thank u|thanks a lot|thank you very much|appreciate it)$")) {
            return Intent.THANKS;
        }
        if (norm.matches("^(ok|okay|alright|alrighty|got it|cool|fine|noted|understood|sure thing|hmm|great|nice)$")) {
            return Intent.ACKNOWLEDGEMENT;
        }
        if (norm.matches("^(yes|yeah|yep|yup|sure|please|go ahead|yes please)$")) {
            return Intent.AFFIRMATIVE;
        }
        if (norm.matches("^(no|nope|nah|not now|nothing|no thanks|no thank you)$")) {
            return Intent.NEGATIVE;
        }
        if (norm.matches("^(help|what can you do|options|commands|menu)$")) {
            return Intent.HELP;
        }

        // Role boundary checks before domain matching
        if ("STUDENT".equals(role) && (norm.contains("all student") || norm.contains("other student")
                || norm.contains("all faculty") || norm.contains("department overview"))) {
            return Intent.UNAUTHORIZED_SCOPE;
        }
        if ("FACULTY".equals(role) && (norm.contains("all student") || norm.contains("other faculty")
                || norm.contains("department overview"))) {
            return Intent.UNAUTHORIZED_SCOPE;
        }

        if (norm.matches("^(tell me more|more|more details|show details|details|explain this|explain|elaborate|expand)$")) {
            return Intent.FOLLOW_UP_EXPAND;
        }
        if (norm.matches("^(and labs|what about labs|only labs|labs\\??|show labs too)$")) {
            return Intent.FOLLOW_UP_LABS;
        }
        if ((norm.contains("today") || norm.contains("tomorrow") || norm.contains("next week") || extractDayOfWeek(norm) != null)
                && !norm.contains("attendance") && !norm.contains("mark") && !norm.contains("subject")) {
            return norm.contains("timetable") || norm.contains("schedule") || norm.contains("class")
                    ? Intent.TIMETABLE
                    : Intent.FOLLOW_UP_TIME;
        }

        if (norm.contains("lab")) return Intent.LABS;
        if (norm.contains("timetable") || norm.contains("schedule")) return Intent.TIMETABLE;
        if (norm.contains("attendance")) return Intent.ATTENDANCE;
        if (norm.contains("mark") || norm.contains("grade") || norm.contains("score") || norm.contains("assessment")) {
            return Intent.MARKS;
        }
        if (norm.contains("subject") || norm.contains("course")) return Intent.SUBJECTS;
        if ("ADMIN".equals(role)) {
            if (norm.contains("student")) return Intent.STUDENTS;
            if (norm.contains("faculty") || norm.contains("teacher")) return Intent.FACULTY;
            if (norm.contains("class") || norm.contains("section")) return Intent.CLASSES;
            if (norm.contains("overview") || norm.contains("summary") || norm.contains("dashboard")
                    || norm.contains("how many") || norm.contains("count") || norm.contains("department")) {
                return Intent.OVERVIEW;
            }
        } else if (norm.contains("overview") || norm.contains("summary") || norm.contains("my profile")) {
            return Intent.OVERVIEW;
        }

        // Check if message is a short follow-up referencing previous topic
        String lastTopic = inferLastTopic(history);
        if (lastTopic != null && (norm.startsWith("what about") || norm.startsWith("how about") || norm.startsWith("and "))) {
            return switch (lastTopic) {
                case "TIMETABLE", "LABS" -> Intent.TIMETABLE;
                case "ATTENDANCE" -> Intent.ATTENDANCE;
                case "SUBJECTS" -> Intent.SUBJECTS;
                case "MARKS" -> Intent.MARKS;
                default -> Intent.UNKNOWN;
            };
        }

        return Intent.UNKNOWN;
    }

    private String respondConversational(
            Intent intent,
            String norm,
            String role,
            String email,
            List<AssistantChatRequest.ChatTurn> history
    ) {
        return switch (intent) {
            case GREETING -> {
                if (norm.contains("morning")) yield "Good morning! How can I assist you today?";
                if (norm.contains("afternoon")) yield "Good afternoon! How can I help you today?";
                if (norm.contains("evening")) yield "Good evening! How can I help you today?";
                yield "hello".equals(norm)
                        ? "Hello! What would you like to know?"
                        : "Hey! How can I help you today?";
            }
            case ACKNOWLEDGEMENT -> {
                if ("hmm".equals(norm)) yield "Take your time. I'm here if you need help.";
                if ("got it".equals(norm)) yield "Great! Let me know if you need anything else.";
                yield "Alright! Let me know if you need anything.";
            }
            case THANKS -> "You're welcome! Let me know if you need anything else.";
            case NEGATIVE -> "No problem! Let me know anytime if you need help with your CSITOS records.";
            case HELP -> switch (role) {
                case "ADMIN" -> "I can help you check department counts, students, faculty, classes, subjects, timetable entries, and lab allocations. What would you like to see?";
                case "FACULTY" -> "I can help you check your personal timetable, lab sessions, assigned subjects, and attendance sessions. What would you like to check?";
                default -> "I can help you check your class timetable, lab schedule, semester subjects, attendance, and published internal marks. What would you like to see?";
            };
            case AFFIRMATIVE -> handleAffirmativeFollowUp(role, email, history);
            default -> null;
        };
    }

    private String handleAffirmativeFollowUp(String role, String email, List<AssistantChatRequest.ChatTurn> history) {
        String lastAssistant = lastMessageByRole(history, "assistant");
        if (lastAssistant == null) {
            return "Sure! What would you like to check—your timetable, subjects, or attendance?";
        }
        String lastLower = lastAssistant.toLowerCase(Locale.ROOT);
        if (lastLower.contains("timetable") || lastLower.contains("lab") || lastLower.contains("tomorrow") || lastLower.contains("today")) {
            return retrieveSelectiveData(Intent.TIMETABLE, "timetable", role, email, history, new ArrayList<>());
        }
        if (lastLower.contains("attendance")) {
            return retrieveSelectiveData(Intent.ATTENDANCE, "attendance", role, email, history, new ArrayList<>());
        }
        if (lastLower.contains("subject")) {
            return retrieveSelectiveData(Intent.SUBJECTS, "subjects", role, email, history, new ArrayList<>());
        }
        if (lastLower.contains("mark")) {
            return retrieveSelectiveData(Intent.MARKS, "marks", role, email, history, new ArrayList<>());
        }
        return "Sure! What would you like to check next?";
    }

    private String retrieveSelectiveData(
            Intent intent,
            String norm,
            String role,
            String email,
            List<AssistantChatRequest.ChatTurn> history,
            List<String> sources
    ) {
        if (intent == Intent.FOLLOW_UP_EXPAND) {
            return handleExpandFollowUp(role, email, history, sources);
        }
        if (intent == Intent.FOLLOW_UP_TIME) {
            String lastTopic = inferLastTopic(history);
            if ("TIMETABLE".equals(lastTopic) || "LABS".equals(lastTopic) || lastTopic == null) {
                return answerTimetable(role, email, norm, "LABS".equals(lastTopic), sources);
            }
            return "Could you clarify what you'd like to check for that day—for example, your timetable or lab sessions?";
        }
        if (intent == Intent.FOLLOW_UP_LABS) {
            return answerTimetable(role, email, norm, true, sources);
        }
        if (intent == Intent.UNKNOWN) {
            return "I'm not sure I caught what you're looking for. Could you clarify—for example, ask about your timetable, lab allocations, subjects, or attendance?";
        }

        return switch (intent) {
            case LABS -> answerTimetable(role, email, norm, true, sources);
            case TIMETABLE -> answerTimetable(role, email, norm, false, sources);
            case ATTENDANCE -> answerAttendance(role, email, false, sources);
            case MARKS -> answerMarks(role, email, sources);
            case SUBJECTS -> answerSubjects(role, email, sources);
            case STUDENTS -> answerAdminStudents(sources);
            case FACULTY -> answerAdminFaculty(sources);
            case CLASSES -> answerAdminClasses(sources);
            case OVERVIEW -> answerOverview(role, email, sources);
            default -> "Could you clarify what you'd like to check?";
        };
    }

    private String handleExpandFollowUp(
            String role,
            String email,
            List<AssistantChatRequest.ChatTurn> history,
            List<String> sources
    ) {
        String lastTopic = inferLastTopic(history);
        if (lastTopic == null) {
            return "Could you let me know which topic you'd like more details on—such as your timetable, attendance, subjects, or marks?";
        }
        return switch (lastTopic) {
            case "ATTENDANCE" -> answerAttendance(role, email, true, sources);
            case "TIMETABLE" -> answerTimetable(role, email, "all", false, sources);
            case "LABS" -> answerTimetable(role, email, "all", true, sources);
            case "SUBJECTS" -> answerSubjects(role, email, sources);
            case "MARKS" -> answerMarks(role, email, sources);
            case "STUDENTS" -> answerAdminStudents(sources);
            case "FACULTY" -> answerAdminFaculty(sources);
            case "CLASSES" -> answerAdminClasses(sources);
            default -> answerOverview(role, email, sources);
        };
    }

    private String answerTimetable(String role, String email, String norm, boolean labOnly, List<String> sources) {
        sources.add(labOnly ? "lab_allocations" : "timetable_entries");
        if (labOnly) sources.add("timetable_entries");

        List<TimetableEntryResponse> list = switch (role) {
            case "ADMIN" -> timetableService.list(null, null, null, null, null, labOnly);
            case "FACULTY" -> timetableService.myFacultyTimetable(email, null, labOnly);
            default -> timetableService.myStudentTimetable(email, null).stream()
                    .filter(t -> !labOnly || t.labAllocated())
                    .toList();
        };

        DayOfWeek requestedDay = resolveRequestedDay(norm);
        if (requestedDay != null) {
            List<TimetableEntryResponse> dayFiltered = list.stream()
                    .filter(t -> t.dayOfWeek() == requestedDay)
                    .toList();
            String dayLabel = norm.contains("tomorrow")
                    ? "tomorrow (" + requestedDay + ")"
                    : norm.contains("today") ? "today (" + requestedDay + ")" : requestedDay.toString();
            if (dayFiltered.isEmpty()) {
                return "You have no " + (labOnly ? "lab sessions" : "classes") + " scheduled for " + dayLabel + ".";
            }
            return (labOnly ? "Lab schedule for " : "Timetable for ") + dayLabel + ":\n" + formatTimetable(dayFiltered);
        }

        if (list.isEmpty()) {
            if ("STUDENT".equals(role) && studentRepository.findByUser_Email(email).isEmpty()) {
                return "Your student profile is not linked to a class yet, so no timetable is available.";
            }
            return labOnly ? "There are no lab allocations scheduled right now." : "There are no timetable entries scheduled right now.";
        }
        String header = labOnly ? "Lab Allocations (" + list.size() + "):" : "Timetable (" + list.size() + "):";
        return header + "\n" + formatTimetable(list);
    }

    private String answerAttendance(String role, String email, boolean detailed, List<String> sources) {
        if ("ADMIN".equals(role)) {
            sources.add("attendance_sessions");
            List<AttendanceSession> sessions = attendanceSessionRepository.findAllByOrderBySessionDateDescStartTimeDesc();
            long openCount = sessions.stream().filter(s -> "OPEN".equalsIgnoreCase(s.getStatus().name())).count();
            return String.format("Department Attendance: %d total session(s), %d currently OPEN.", sessions.size(), openCount);
        }
        if ("FACULTY".equals(role)) {
            sources.add("attendance_sessions");
            var facOpt = facultyRepository.findByUser_EmailIgnoreCase(email);
            if (facOpt.isEmpty()) return "No faculty profile is linked to your account.";
            List<AttendanceSession> sessions = attendanceSessionRepository
                    .findByFacultySubject_Faculty_IdOrderBySessionDateDescStartTimeDesc(facOpt.get().getId());
            if (sessions.isEmpty()) return "You have not created any attendance sessions yet.";
            long openCount = sessions.stream().filter(s -> "OPEN".equalsIgnoreCase(s.getStatus().name())).count();
            String base = String.format("You have %d attendance session(s) (%d currently OPEN).", sessions.size(), openCount);
            if (!detailed) return base;
            String recent = sessions.stream().limit(5)
                    .map(s -> "• " + s.getSessionDate() + " | " + s.getFacultySubject().getSubject().getSubjectCode() + " | " + s.getStatus())
                    .collect(Collectors.joining("\n"));
            return base + "\nRecent sessions:\n" + recent;
        }
        sources.add("attendance_records");
        var stuOpt = studentRepository.findByUser_Email(email);
        if (stuOpt.isEmpty()) {
            return "Your student profile is not linked yet, so attendance records are unavailable.";
        }
        List<AttendanceRecord> recs = attendanceRecordRepository
                .findByStudentSemester_Student_IdOrderByAttendanceSession_SessionDateDesc(stuOpt.get().getId());
        if (recs.isEmpty()) {
            return "You do not have any attendance records recorded yet.";
        }
        long present = recs.stream().filter(r -> r.getStatus() == AttendanceStatus.PRESENT).count();
        long late = recs.stream().filter(r -> r.getStatus() == AttendanceStatus.LATE).count();
        long absent = recs.stream().filter(r -> r.getStatus() == AttendanceStatus.ABSENT).count();
        double pct = ((present + late) * 100.0) / recs.size();
        String summary = String.format("Your attendance is %.1f%% (%d/%d sessions attended).", pct, present + late, recs.size());
        if (!detailed) return summary;
        return summary + String.format("\nBreakdown: %d Present, %d Late, %d Absent.", present, late, absent);
    }

    private String answerMarks(String role, String email, List<String> sources) {
        if (!"STUDENT".equals(role)) {
            return "Internal marks summaries here are available for student accounts. As " + role + ", please use the Internal Marks page for class-wide assessments.";
        }
        sources.add("student_marks");
        List<StudentMarks> marks = studentMarksRepository.findByStudent_User_EmailIgnoreCaseAndAssessment_PublishedTrue(email);
        if (marks.isEmpty()) {
            return "You do not have any published internal marks yet.";
        }
        String list = marks.stream()
                .map(m -> "• " + m.getAssessment().getSubject().getSubjectCode() + " (" + m.getAssessment().getAssessmentType() + "): "
                        + m.getObtainedMarks() + "/" + m.getAssessment().getMaximumMarks())
                .collect(Collectors.joining("\n"));
        return "Your Published Internal Marks (" + marks.size() + "):\n" + list;
    }

    private String answerSubjects(String role, String email, List<String> sources) {
        if ("ADMIN".equals(role)) {
            sources.add("subjects");
            List<Subject> all = subjectRepository.findAll();
            if (all.isEmpty()) return "No subjects are configured yet.";
            return "Subjects (" + all.size() + "):\n" + all.stream().limit(12)
                    .map(s -> "• " + s.getSubjectCode() + " — " + s.getSubjectName() + " (Sem " + s.getSemester() + ", " + s.getSubjectType() + ")")
                    .collect(Collectors.joining("\n"));
        }
        if ("FACULTY".equals(role)) {
            sources.add("faculty_subject_assignments");
            var facOpt = facultyRepository.findByUser_EmailIgnoreCase(email);
            if (facOpt.isEmpty()) return "No faculty profile is linked to your account.";
            List<FacultySubject> assigned = facultySubjectRepository.findByFaculty_IdOrderByAcademicYearDescSemesterAsc(facOpt.get().getId());
            if (assigned.isEmpty()) return "You have no subjects assigned yet.";
            return "Your Assigned Subjects (" + assigned.size() + "):\n" + assigned.stream()
                    .map(a -> "• " + a.getSubject().getSubjectCode() + " — " + a.getSubject().getSubjectName() + " (Sem " + a.getSemester() + ", " + a.getAcademicYear() + ")")
                    .collect(Collectors.joining("\n"));
        }
        sources.add("subjects");
        var stuOpt = studentRepository.findByUser_Email(email);
        if (stuOpt.isEmpty()) {
            return "Your student profile is not linked yet, so semester subjects cannot be determined.";
        }
        Student stu = stuOpt.get();
        List<Subject> sems = subjectRepository.findAll().stream()
                .filter(s -> s.isActive() && s.getSemester().equals(stu.getSemester()))
                .toList();
        if (sems.isEmpty()) return "No active subjects are listed for Semester " + stu.getSemester() + " yet.";
        return "Semester " + stu.getSemester() + " Subjects (" + sems.size() + "):\n" + sems.stream()
                .map(s -> "• " + s.getSubjectCode() + " — " + s.getSubjectName() + " (" + s.getSubjectType() + ")")
                .collect(Collectors.joining("\n"));
    }

    private String answerAdminStudents(List<String> sources) {
        sources.add("students");
        List<Student> list = studentRepository.findAllByOrderByEnrollmentNumberAsc();
        if (list.isEmpty()) return "No linked student profiles exist yet.";
        return "Linked Students (" + list.size() + "):\n" + list.stream().limit(10)
                .map(s -> "• " + s.getUser().getFullName() + " (" + s.getEnrollmentNumber() + ", Sem " + s.getSemester() + ")")
                .collect(Collectors.joining("\n"));
    }

    private String answerAdminFaculty(List<String> sources) {
        sources.add("faculty_profiles");
        List<Faculty> list = facultyRepository.findAllByOrderByEmployeeIdAsc();
        if (list.isEmpty()) return "No faculty profiles are registered yet.";
        return "Faculty (" + list.size() + "):\n" + list.stream().limit(10)
                .map(f -> "• " + f.getUser().getFullName() + " (" + f.getEmployeeId() + ", " + f.getDesignation() + ")")
                .collect(Collectors.joining("\n"));
    }

    private String answerAdminClasses(List<String> sources) {
        sources.add("class_sections");
        List<ClassSection> list = classSectionRepository.findAll();
        if (list.isEmpty()) return "No class sections exist yet.";
        return "Classes (" + list.size() + "):\n" + list.stream().limit(12)
                .map(c -> "• " + c.getClassName() + " (Sem " + c.getSemester() + ", " + c.getAcademicYear() + ")")
                .collect(Collectors.joining("\n"));
    }

    private String answerOverview(String role, String email, List<String> sources) {
        if ("ADMIN".equals(role)) {
            sources.addAll(List.of("students", "faculty_profiles", "class_sections", "subjects", "timetable_entries"));
            List<TimetableEntryResponse> tt = timetableService.list(null, null, null, null, null, false);
            long labs = tt.stream().filter(TimetableEntryResponse::labAllocated).count();
            return String.format(
                    "CSITOS Department Overview:\n• Linked Students: %d\n• Faculty: %d\n• Classes: %d\n• Subjects: %d\n• Timetable Entries: %d (Labs: %d)",
                    studentRepository.count(), facultyRepository.count(), classSectionRepository.count(), subjectRepository.count(), tt.size(), labs);
        }
        if ("FACULTY".equals(role)) {
            sources.add("faculty_profiles");
            var facOpt = facultyRepository.findByUser_EmailIgnoreCase(email);
            if (facOpt.isEmpty()) return "No faculty profile is linked to your account.";
            Faculty fac = facOpt.get();
            return String.format("Faculty Profile: %s (%s, %s).", fac.getUser().getFullName(), fac.getEmployeeId(), fac.getDesignation());
        }
        sources.add("students");
        var stuOpt = studentRepository.findByUser_Email(email);
        if (stuOpt.isEmpty()) return "Your student profile is not linked yet.";
        Student stu = stuOpt.get();
        return String.format("Student Profile: %s (%s · Sem %d, %s).",
                stu.getUser().getFullName(), stu.getEnrollmentNumber(), stu.getSemester(), stu.getAcademicYear());
    }

    private DayOfWeek resolveRequestedDay(String norm) {
        LocalDate today = LocalDate.now(PORTAL_ZONE);
        if (norm.contains("today")) return today.getDayOfWeek();
        if (norm.contains("tomorrow")) return today.plusDays(1).getDayOfWeek();
        return extractDayOfWeek(norm);
    }

    private DayOfWeek extractDayOfWeek(String norm) {
        for (DayOfWeek day : DayOfWeek.values()) {
            if (norm.contains(day.name().toLowerCase(Locale.ROOT))) {
                return day;
            }
        }
        return null;
    }

    private String inferLastTopic(List<AssistantChatRequest.ChatTurn> history) {
        if (history == null || history.isEmpty()) return null;
        for (int i = history.size() - 1; i >= 0; i--) {
            AssistantChatRequest.ChatTurn t = history.get(i);
            if (t == null || t.content() == null) continue;
            String c = t.content().toLowerCase(Locale.ROOT);
            if (c.contains("lab")) return "LABS";
            if (c.contains("timetable") || c.contains("schedule")) return "TIMETABLE";
            if (c.contains("attendance")) return "ATTENDANCE";
            if (c.contains("mark") || c.contains("grade")) return "MARKS";
            if (c.contains("subject")) return "SUBJECTS";
            if (c.contains("student")) return "STUDENTS";
            if (c.contains("faculty")) return "FACULTY";
            if (c.contains("class")) return "CLASSES";
        }
        return null;
    }

    private String lastMessageByRole(List<AssistantChatRequest.ChatTurn> history, String targetRole) {
        if (history == null || history.isEmpty()) return null;
        for (int i = history.size() - 1; i >= 0; i--) {
            AssistantChatRequest.ChatTurn turn = history.get(i);
            if (turn != null && targetRole.equalsIgnoreCase(turn.role()) && turn.content() != null) {
                return turn.content();
            }
        }
        return null;
    }

    private boolean hasConfiguredLlm() {
        return (geminiApiKey != null && !geminiApiKey.isBlank())
                || (openaiApiKey != null && !openaiApiKey.isBlank());
    }

    private String formatTimetable(List<TimetableEntryResponse> list) {
        return list.stream()
                .limit(10)
                .map(t -> String.format("• %s %s–%s | %s | %s (%s) | %s%s",
                        t.dayOfWeek(),
                        t.startTime().toString().substring(0, 5),
                        t.endTime().toString().substring(0, 5),
                        t.className(),
                        t.subjectName(),
                        t.facultyName(),
                        t.room(),
                        t.labAllocated() ? " [Lab: " + t.batchName() + "]" : ""))
                .collect(Collectors.joining("\n"));
    }

    private String tryGenerateWithLlm(
            String role,
            String userMessage,
            String groundedContext,
            List<AssistantChatRequest.ChatTurn> history
    ) {
        try {
            StringBuilder historyText = new StringBuilder();
            if (history != null && !history.isEmpty()) {
                int start = Math.max(0, history.size() - 6);
                for (int i = start; i < history.size(); i++) {
                    var h = history.get(i);
                    historyText.append(h.role()).append(": ").append(h.content()).append("\n");
                }
            }

            String systemPrompt = "You are the CSITOS Department Portal Smart Assistant. "
                    + "Answer naturally and concisely using ONLY the verified database data below for role " + role + ". "
                    + "Never invent records, never expose other users' private data, and never claim to modify data.\n\n"
                    + "Verified Data:\n" + groundedContext;

            if (geminiApiKey != null && !geminiApiKey.isBlank()) {
                String prompt = systemPrompt + "\n\nRecent Conversation:\n" + historyText + "\nUser: " + userMessage;
                String payload = "{\"contents\":[{\"parts\":[{\"text\":" + jsonString(prompt) + "}]}]}";
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + geminiApiKey.trim()))
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofSeconds(15))
                        .POST(HttpRequest.BodyPublishers.ofString(payload))
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 200) {
                    return extractJsonField(resp.body(), "\"text\"");
                }
            } else if (openaiApiKey != null && !openaiApiKey.isBlank()) {
                StringBuilder msgs = new StringBuilder("[{\"role\":\"system\",\"content\":")
                        .append(jsonString(systemPrompt)).append("}");
                if (history != null) {
                    int start = Math.max(0, history.size() - 6);
                    for (int i = start; i < history.size(); i++) {
                        var h = history.get(i);
                        msgs.append(",{\"role\":\"")
                                .append("assistant".equals(h.role()) ? "assistant" : "user")
                                .append("\",\"content\":").append(jsonString(h.content())).append("}");
                    }
                }
                msgs.append(",{\"role\":\"user\",\"content\":").append(jsonString(userMessage)).append("}]");
                String payload = "{\"model\":\"gpt-4o-mini\",\"temperature\":0.2,\"messages\":" + msgs + "}";
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.openai.com/v1/chat/completions"))
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + openaiApiKey.trim())
                        .timeout(Duration.ofSeconds(15))
                        .POST(HttpRequest.BodyPublishers.ofString(payload))
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 200) {
                    return extractJsonField(resp.body(), "\"content\"");
                }
            }
        } catch (Exception ignored) {
            // Fall back safely to deterministic DB-grounded response
        }
        return null;
    }

    private String jsonString(String value) {
        if (value == null) return "\"\"";
        String escaped = value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
        return "\"" + escaped + "\"";
    }

    private String extractJsonField(String json, String key) {
        int idx = json.indexOf(key);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + key.length());
        if (colon < 0) return null;
        int start = json.indexOf('"', colon + 1);
        if (start < 0) return null;
        StringBuilder sb = new StringBuilder();
        boolean escape = false;
        for (int i = start + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escape) {
                switch (c) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> sb.append(c);
                }
                escape = false;
            } else if (c == '\\') {
                escape = true;
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        return null;
    }
}

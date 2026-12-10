package com.csitos.timetable;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.csitos.auth.service.JwtService;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.entity.StudentClassAssignment;
import com.csitos.classroom.repository.ClassSectionRepository;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.notification.repository.NotificationRepository;
import com.csitos.notification.service.TimetableNotificationScheduler;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.timetable.controller.TimetableUploadController;
import com.csitos.timetable.ocr.TimetableImagePreprocessor;
import com.csitos.timetable.entity.SubstituteRequest;
import com.csitos.timetable.entity.TimetableEntry;
import com.csitos.timetable.repository.*;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class TimetableWorkflowIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private FacultyRepository facultyRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private ClassSectionRepository classSectionRepository;
    @Autowired private StudentClassAssignmentRepository studentClassAssignmentRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private TimetableEntryRepository timetableEntryRepository;
    @Autowired private TimetableUploadRepository timetableUploadRepository;
    @Autowired private LabRepository labRepository;
    @Autowired private FacultyAvailabilityRepository facultyAvailabilityRepository;
    @Autowired private SubstituteRequestRepository substituteRequestRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private TimetableNotificationScheduler scheduler;
    @Autowired private TimetableUploadController uploadController;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private User adminUser;
    private User faculty1User;
    private User faculty2User;
    private User studentUser;
    private Faculty faculty1;
    private Faculty faculty2;
    private Student student;
    private ClassSection classSection;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters((Filter) springSecurityFilterChain)
                .build();

        notificationRepository.deleteAll();
        substituteRequestRepository.deleteAll();
        facultyAvailabilityRepository.deleteAll();
        timetableEntryRepository.deleteAll();
        timetableUploadRepository.deleteAll();
        labRepository.deleteAll();
        studentClassAssignmentRepository.deleteAll();
        studentRepository.deleteAll();
        classSectionRepository.deleteAll();
        facultyRepository.deleteAll();
        subjectRepository.deleteAll();
        userRepository.deleteAll();

        adminUser = userRepository.save(new User("Admin User", "admin.tt@example.com", "hash", Role.ADMIN));
        faculty1User = userRepository.save(new User("Dr. Amit Sharma", "amit.tt@example.com", "hash", Role.FACULTY));
        faculty2User = userRepository.save(new User("Prof. Sanvi Nahar", "sanvi.tt@example.com", "hash", Role.FACULTY));
        studentUser = userRepository.save(new User("Rajni Student", "rajni.tt@example.com", "hash", Role.STUDENT));

        faculty1 = new Faculty();
        faculty1.setUser(faculty1User);
        faculty1.setEmployeeId("EMP-101");
        faculty1.setDesignation("Associate Professor");
        faculty1.setSpecialization("Algorithms");
        faculty1 = facultyRepository.save(faculty1);

        faculty2 = new Faculty();
        faculty2.setUser(faculty2User);
        faculty2.setEmployeeId("EMP-102");
        faculty2.setDesignation("Assistant Professor");
        faculty2.setSpecialization("Operating Systems");
        faculty2 = facultyRepository.save(faculty2);

        classSection = new ClassSection();
        classSection.setClassName("CI-1");
        classSection.setSemester(1);
        classSection.setAcademicYear("2026-2027");
        classSection.setActive(true);
        classSection.setFacultyInCharge(faculty1);
        classSection = classSectionRepository.save(classSection);

        student = new Student();
        student.setUser(studentUser);
        student.setEnrollmentNumber("CSIT-2026-01");
        student.setSemester(1);
        student.setAcademicYear("2026-2027");
        student = studentRepository.save(student);

        StudentClassAssignment assignment = new StudentClassAssignment();
        assignment.setStudent(student);
        assignment.setClassSection(classSection);
        assignment.setAcademicYear("2026-2027");
        assignment.setActive(true);
        studentClassAssignmentRepository.save(assignment);
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user);
    }

    @Test
    void roleAuthorizationIsEnforcedAcrossTimetableLabsAndNotifications() throws Exception {
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/labs")).andExpect(status().isUnauthorized());

        for (User u : List.of(adminUser, faculty1User, studentUser)) {
            mockMvc.perform(get("/api/notifications").header("Authorization", bearer(u)))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(u)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.count").value(0));
            mockMvc.perform(get("/api/labs").header("Authorization", bearer(u)))
                    .andExpect(status().isOk());
        }

        // Only ADMIN can access alerts summary, upload, and lab mutations
        mockMvc.perform(get("/api/timetable/admin/summary").header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/timetable/admin/summary").header("Authorization", bearer(faculty1User)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/timetable/admin/summary").header("Authorization", bearer(studentUser)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/labs")
                        .header("Authorization", bearer(faculty1User))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Lab 1\",\"number\":\"L-1\",\"location\":\"Block A\",\"capacity\":30}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadValidationAndOcrRowParsingWorkCorrectly() throws Exception {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);
        mockMvc.perform(multipart("/api/timetable/uploads").file(empty)
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isBadRequest());

        MockMultipartFile txt = new MockMultipartFile("file", "bad.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/timetable/uploads").file(txt)
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isUnsupportedMediaType());

        // Unreadable corrupt image bytes return 422 Unprocessable Entity
        MockMultipartFile corrupt = new MockMultipartFile("image", "schedule.jpg", "application/octet-stream", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});
        mockMvc.perform(multipart("/api/timetable/uploads").file(corrupt)
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isUnprocessableEntity());

        // Fallback multipart field name ("image") and valid PNG image extracts OCR text and rows
        MockMultipartFile img = new MockMultipartFile("image", "schedule.png", "application/octet-stream", renderTestTimetablePng());
        mockMvc.perform(multipart("/api/timetable/uploads").file(img)
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("schedule.png"))
                .andExpect(jsonPath("$.status").value("REVIEW_REQUIRED"))
                .andExpect(jsonPath("$.rawText", containsStringIgnoringCase("monday")))
                .andExpect(jsonPath("$.rows.length()", greaterThanOrEqualTo(1)));

        // Non-timetable image returns rawText and empty structured rows
        MockMultipartFile nonTable = new MockMultipartFile("file", "notes.png", "image/png", renderPlainTextPng("Hello CSITOS Portal"));
        mockMvc.perform(multipart("/api/timetable/uploads").file(nonTable)
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rawText", containsString("CSITOS")))
                .andExpect(jsonPath("$.rows", hasSize(0)));

        // Verify flexible OCR row parser (abbreviated day + 1-digit / AM-PM times)
        var extractor = new com.csitos.timetable.ocr.TimetableStructureExtractor();
        var parsed = extractor.parseDelimitedLines(
                "Class | Subject | Faculty | Day | Start | End | Room | Lab\n"
                        + "CI-1 | Data Structures | Dr. Amit Sharma | Mon | 9:00 | 10:30 AM | TBD | YES"
        );
        assertEquals(1, parsed.size());
        assertEquals("MONDAY", parsed.get(0).day());
        assertEquals("09:00", parsed.get(0).startTime());
        assertEquals("10:30", parsed.get(0).endTime());
        assertTrue(parsed.get(0).labRequired());
    }

    private byte[] renderTestTimetablePng() throws Exception {
        BufferedImage img = new BufferedImage(1000, 320, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 1000, 320);
        g.setColor(Color.DARK_GRAY);
        g.drawRect(20, 20, 940, 260);
        g.drawLine(250, 20, 250, 280);
        g.drawLine(600, 20, 600, 280);
        g.drawLine(20, 100, 960, 100);
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 28));
        g.drawString("Monday", 360, 72);
        g.drawString("Tuesday", 710, 72);
        g.setFont(new Font("SansSerif", Font.PLAIN, 22));
        g.drawString("08:00 AM - 10:00 AM", 32, 185);
        g.drawString("Mathematics", 320, 165);
        g.drawString("Room 301", 320, 205);
        g.drawString("Physics Lab", 680, 165);
        g.drawString("Sci. Lab 1", 680, 205);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private byte[] renderPlainTextPng(String text) throws Exception {
        BufferedImage img = new BufferedImage(600, 160, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 600, 160);
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 28));
        g.drawString(text, 40, 90);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void completeEndToEndWorkflowFromUploadToReassignmentAndNotifications() throws Exception {
        ZoneId zone = ZoneId.of("Asia/Kolkata");
        LocalDate today = LocalDate.now(zone);
        DayOfWeek todayDow = today.getDayOfWeek();
        LocalTime now = LocalTime.now(zone);
        // Pick a start time safely later today (or if very late, still test with explicit classDate)
        LocalTime start1 = now.plusMinutes(20).isAfter(LocalTime.of(22, 0))
                ? LocalTime.of(10, 0)
                : now.plusMinutes(20).withSecond(0).withNano(0);
        LocalTime end1 = start1.plusHours(1);

        // 1. Admin creates labs (one too small, one unavailable, one suitable)
        mockMvc.perform(post("/api/labs").header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Tiny Lab","number":"L-TINY","location":"Block B","capacity":0,"supportedSubjects":"Data Structures Lab","available":true}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/labs").header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Maint Lab","number":"L-MAINT","location":"Block B","capacity":50,"supportedSubjects":"Data Structures Lab","available":false}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/labs").header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Agile Lab","number":"340","location":"Third Block","capacity":60,"equipment":"60 PCs","supportedSubjects":"Data Structures Lab, Algorithms","available":true}
                                """))
                .andExpect(status().isCreated());

        // Duplicate lab number returns 409
        mockMvc.perform(post("/api/labs").header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Agile Lab Dup","number":"340","location":"Third Block","capacity":60}
                                """))
                .andExpect(status().isConflict());

        // 2. Admin uploads timetable image and saves reviewed drafts
        MockMultipartFile uploadFile = new MockMultipartFile("file", "timetable.png", "image/png", renderTestTimetablePng());
        MvcResult uploadRes = mockMvc.perform(multipart("/api/timetable/uploads").file(uploadFile)
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isCreated())
                .andReturn();
        long uploadId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        String draftPayload = String.format("""
                [
                  {
                    "academicYear": "2026-2027",
                    "semester": 1,
                    "dayOfWeek": "%s",
                    "startTime": "%s",
                    "endTime": "%s",
                    "room": "TBD",
                    "className": "CI-1",
                    "facultyId": %d,
                    "subjectName": "Data Structures Lab",
                    "labAllocated": true,
                    "batchName": "Full class"
                  }
                ]
                """, todayDow.name(), start1.toString().substring(0, 5), end1.toString().substring(0, 5), faculty1.getId());

        MvcResult draftsRes = mockMvc.perform(post("/api/timetable/uploads/" + uploadId + "/entries/drafts")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(draftPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].published").value(false))
                .andReturn();
        long entryId = objectMapper.readTree(draftsRes.getResponse().getContentAsString()).get(0).get("id").asLong();

        // Draft should NOT appear in student timetable or faculty availability before publication
        mockMvc.perform(get("/api/timetable/students/me").header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/timetable/availability/mine").param("date", today.toString())
                        .header("Authorization", bearer(faculty1User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // 3. Admin auto-allocates lab -> selects Agile Lab (340), skipping unavailable Maint Lab
        mockMvc.perform(post("/api/labs/entries/" + entryId + "/allocate")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value("340"))
                .andExpect(jsonPath("$.suitable").value(true));

        // 4. Admin publishes drafts
        mockMvc.perform(patch("/api/timetable/publish-drafts")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].published").value(true))
                .andExpect(jsonPath("$[0].room").value("340"));

        // Conflict detection: creating an overlapping entry in room 340 returns 409
        String conflictPayload = String.format("""
                {
                  "academicYear": "2026-2027",
                  "semester": 1,
                  "dayOfWeek": "%s",
                  "startTime": "%s",
                  "endTime": "%s",
                  "room": "340",
                  "className": "CI-2",
                  "facultyId": %d,
                  "subjectName": "OS Lab",
                  "labAllocated": true,
                  "batchName": "Full class"
                }
                """, todayDow.name(), start1.toString().substring(0, 5), end1.toString().substring(0, 5), faculty2.getId());
        mockMvc.perform(post("/api/timetable")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conflictPayload))
                .andExpect(status().isConflict());

        // 5. Lab availability reflects published allocation
        mockMvc.perform(get("/api/labs").header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.number=='L-MAINT')].status").value(hasItem("UNAVAILABLE")));

        // 6. Faculty availability shows published class & candidate list includes faculty2
        mockMvc.perform(get("/api/timetable/availability/mine").param("date", today.toString())
                        .header("Authorization", bearer(faculty1User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].entryId").value(entryId))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        mockMvc.perform(get("/api/timetable/substitutions/candidates")
                        .param("entryId", String.valueOf(entryId))
                        .param("classDate", today.toString())
                        .header("Authorization", bearer(faculty1User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(faculty2.getId()));

        // 7. Faculty1 requests substitute faculty2 -> notifies faculty2 & admin
        mockMvc.perform(post("/api/timetable/" + entryId + "/availability")
                        .header("Authorization", bearer(faculty1User))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"classDate\":\"%s\",\"substituteFacultyId\":%d,\"reason\":\"Conference\"}", today, faculty2.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBSTITUTE_PENDING"));

        // Faculty2 sees request and REJECTS it -> alerts Admin & Faculty1
        MvcResult myReqs = mockMvc.perform(get("/api/timetable/substitutions/mine")
                        .header("Authorization", bearer(faculty2User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].requestStatus").value("PENDING"))
                .andReturn();
        long req1Id = objectMapper.readTree(myReqs.getResponse().getContentAsString()).get(0).get("requestId").asLong();

        mockMvc.perform(put("/api/timetable/substitutions/" + req1Id + "/decision")
                        .header("Authorization", bearer(faculty2User))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accepted\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestStatus").value("REJECTED"))
                .andExpect(jsonPath("$.status").value("SUBSTITUTE_REJECTED"));

        // Admin sees rejected request in timetable alerts
        mockMvc.perform(get("/api/timetable/admin/summary")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rejectedRequests[0].requestId").value(req1Id));

        // 8. Admin reassigns the failed request to faculty2, then force-ages it to test timeout handling
        MvcResult reassignRes = mockMvc.perform(post("/api/timetable/admin/substitutions/" + req1Id + "/reassign")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"substituteFacultyId\":%d,\"reason\":\"Admin reassigned\"}", faculty2.getId())))
                .andExpect(status().isOk())
                .andReturn();
        long req2Id = objectMapper.readTree(reassignRes.getResponse().getContentAsString()).get("requestId").asLong();

        SubstituteRequest req2 = substituteRequestRepository.findById(req2Id).orElseThrow();
        ReflectionTestUtils.setField(req2, "createdAt", LocalDateTime.now().minusMinutes(30));
        substituteRequestRepository.save(req2);
        scheduler.expireSubstituteRequests();

        // Admin sees timed-out request in summary and reassigns again; faculty2 ACCEPTS
        mockMvc.perform(get("/api/timetable/admin/summary")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timedOutRequests[0].requestId").value(req2Id));

        MvcResult reassign2Res = mockMvc.perform(post("/api/timetable/admin/substitutions/" + req2Id + "/reassign")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"substituteFacultyId\":%d,\"reason\":\"Second attempt\"}", faculty2.getId())))
                .andExpect(status().isOk())
                .andReturn();
        long req3Id = objectMapper.readTree(reassign2Res.getResponse().getContentAsString()).get("requestId").asLong();

        mockMvc.perform(put("/api/timetable/substitutions/" + req3Id + "/decision")
                        .header("Authorization", bearer(faculty2User))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accepted\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestStatus").value("ACCEPTED"))
                .andExpect(jsonPath("$.status").value("SUBSTITUTE_CONFIRMED"));

        // 9. Student sees published timetable and confirmed substitute faculty
        mockMvc.perform(get("/api/timetable/students/me").header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].room").value("340"));

        mockMvc.perform(get("/api/timetable/students/me/updates")
                        .param("date", today.toString())
                        .header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("SUBSTITUTE_CONFIRMED"))
                .andExpect(jsonPath("$[0].confirmedFaculty").value("Prof. Sanvi Nahar"));

        // 10. Notifications appear in ADMIN and FACULTY inboxes and support mark-read & mark-all-read
        MvcResult adminNotifsRes = mockMvc.perform(get("/api/notifications").header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(3)))
                .andReturn();
        JsonNode adminNotifs = objectMapper.readTree(adminNotifsRes.getResponse().getContentAsString());
        long firstNotifId = adminNotifs.get(0).get("id").asLong();

        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count", greaterThanOrEqualTo(3)));

        mockMvc.perform(patch("/api/notifications/" + firstNotifId + "/read")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        mockMvc.perform(patch("/api/notifications/read-all")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updated", greaterThanOrEqualTo(2)));

        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));

        // 11. Scheduler class reminder sends notification when class starts within lead window
        if (now.plusMinutes(20).isBefore(LocalTime.of(22, 0))) {
            scheduler.notifyUpcomingClasses();
            mockMvc.perform(get("/api/notifications").header("Authorization", bearer(faculty1User)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].category", hasItem("CLASS_REMINDER")));
        } else {
            TimetableEntry savedEntry = timetableEntryRepository.findById(entryId).orElseThrow();
            assertTrue(savedEntry.isPublished());
        }
    }

    @Test
    void validationApprovalPublishUnpublishChangeNotificationsWorkEndToEnd() throws Exception {
        MockMultipartFile uploadFile = new MockMultipartFile("file", "matrix.png", "image/png", renderTestTimetablePng());
        MvcResult uploadRes = mockMvc.perform(multipart("/api/timetable/uploads").file(uploadFile)
                        .param("academicYear", "2026-2027")
                        .param("semester", "1")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isCreated())
                .andReturn();
        long uploadId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        // 1. Batch validation detects missing faculty & overlapping slots
        String invalidBatch = String.format("""
                {
                  "uploadId": %d,
                  "entries": [
                    {
                      "academicYear": "2026-2027", "semester": 1, "dayOfWeek": "WEDNESDAY",
                      "startTime": "10:00", "endTime": "11:00", "room": "Room-301",
                      "className": "CI-1", "facultyId": %d, "subjectName": "Algorithms",
                      "subjectCode": "CSIT-301", "sessionType": "LECTURE"
                    },
                    {
                      "academicYear": "2026-2027", "semester": 1, "dayOfWeek": "WEDNESDAY",
                      "startTime": "10:30", "endTime": "11:30", "room": "Room-302",
                      "className": "CI-2", "facultyId": %d, "subjectName": "OS",
                      "subjectCode": "CSIT-302", "sessionType": "LECTURE"
                    }
                  ]
                }
                """, uploadId, faculty1.getId(), faculty1.getId());
        mockMvc.perform(post("/api/timetable/validate")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBatch))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.errorCount", greaterThanOrEqualTo(1)));

        // Non-admin cannot validate or publish upload
        mockMvc.perform(post("/api/timetable/validate")
                        .header("Authorization", bearer(faculty1User))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBatch))
                .andExpect(status().isForbidden());

        // 2. Clean batch passes validation
        String cleanEntries = String.format("""
                [
                  {
                    "academicYear": "2026-2027", "semester": 1, "dayOfWeek": "WEDNESDAY",
                    "startTime": "10:00", "endTime": "11:00", "room": "Room-301",
                    "className": "CI-1", "facultyId": %d, "subjectName": "Algorithms",
                    "subjectCode": "CSIT-301", "sessionType": "LECTURE", "labAllocated": false
                  }
                ]
                """, faculty1.getId());
        mockMvc.perform(post("/api/timetable/validate")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"uploadId\":" + uploadId + ",\"entries\":" + cleanEntries + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        // 3. Approve and Publish upload -> creates PUBLISHED entry, records publisher, notifies faculty
        MvcResult pubRes = mockMvc.perform(post("/api/timetable/uploads/" + uploadId + "/publish")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cleanEntries))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].published").value(true))
                .andExpect(jsonPath("$[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$[0].publishedBy").value("admin.tt@example.com"))
                .andExpect(jsonPath("$[0].subjectCode").value("CSIT-301"))
                .andReturn();
        long entryId = objectMapper.readTree(pubRes.getResponse().getContentAsString()).get(0).get("id").asLong();

        // Duplicate publish attempt on same upload is blocked with 409 Conflict (no duplicate rows or notifications)
        mockMvc.perform(post("/api/timetable/uploads/" + uploadId + "/publish")
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cleanEntries))
                .andExpect(status().isConflict());

        // Faculty and Student see the newly published entry
        mockMvc.perform(get("/api/timetable/mine").header("Authorization", bearer(faculty1User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subjectCode").value("CSIT-301"));
        mockMvc.perform(get("/api/timetable/students/me").header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subjectCode").value("CSIT-301"));

        // Faculty received TIMETABLE_PUBLISHED notification
        mockMvc.perform(get("/api/notifications").header("Authorization", bearer(faculty1User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].category", hasItem("TIMETABLE_PUBLISHED")));

        // 4. Updating a published entry notifies faculty with TIMETABLE_UPDATED
        String updatedPayload = String.format("""
                {
                  "academicYear": "2026-2027", "semester": 1, "dayOfWeek": "WEDNESDAY",
                  "startTime": "11:00", "endTime": "12:00", "room": "Room-405",
                  "className": "CI-1", "facultyId": %d, "subjectName": "Algorithms",
                  "subjectCode": "CSIT-301", "sessionType": "LECTURE", "labAllocated": false
                }
                """, faculty1.getId());
        mockMvc.perform(put("/api/timetable/" + entryId)
                        .header("Authorization", bearer(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room").value("Room-405"));

        mockMvc.perform(get("/api/notifications").header("Authorization", bearer(faculty1User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].category", hasItem("TIMETABLE_UPDATED")));

        // 5. Unpublishing upload hides entries from students and notifies faculty (TIMETABLE_UNPUBLISHED)
        mockMvc.perform(patch("/api/timetable/uploads/" + uploadId + "/unpublish")
                        .header("Authorization", bearer(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].published").value(false))
                .andExpect(jsonPath("$[0].status").value("DRAFT"));

        mockMvc.perform(get("/api/timetable/students/me").header("Authorization", bearer(studentUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/notifications").header("Authorization", bearer(faculty1User)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].category", hasItem("TIMETABLE_UNPUBLISHED")));
    }
}

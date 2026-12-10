package com.csitos.assessment.service;

import com.csitos.assessment.dto.BulkStudentMarksRequest;
import com.csitos.assessment.dto.EligibleStudentResponse;
import com.csitos.assessment.dto.StudentMarkEntryRequest;
import com.csitos.assessment.entity.Assessment;
import com.csitos.assessment.entity.AssessmentType;
import com.csitos.assessment.entity.StudentMarks;
import com.csitos.assessment.repository.AssessmentRepository;
import com.csitos.assessment.repository.StudentMarksRepository;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.entity.StudentClassAssignment;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.student.entity.Student;
import com.csitos.subject.entity.Subject;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentMarksServiceTest {
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private StudentMarksRepository marksRepository;
    @Mock private StudentClassAssignmentRepository assignmentRepository;
    @Mock private AssessmentService assessmentService;
    @InjectMocks private StudentMarksService service;

    private Assessment assessment;
    private Student student1;
    private Student student2;

    @BeforeEach
    void setUp() {
        User facultyUser = new User("Faculty", "faculty@example.com", "hash", Role.FACULTY);
        Faculty faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", 10L);
        faculty.setUser(facultyUser);
        ClassSection section = new ClassSection();
        ReflectionTestUtils.setField(section, "id", 20L);
        section.setClassName("CI-1");
        section.setSemester(1);
        section.setAcademicYear("2026-2027");
        section.setFacultyInCharge(faculty);
        Subject subject = new Subject();
        ReflectionTestUtils.setField(subject, "id", 30L);
        subject.setSubjectCode("CS101");
        subject.setSubjectName("Programming");
        assessment = new Assessment();
        ReflectionTestUtils.setField(assessment, "id", 40L);
        assessment.setAssessmentType(AssessmentType.MST_1);
        assessment.setMaximumMarks(new BigDecimal("20.00"));
        assessment.setAcademicYear("2026-2027");
        assessment.setSemester(1);
        assessment.setClassSection(section);
        assessment.setSubject(subject);
        assessment.setFaculty(faculty);

        student1 = student(51L, "CS26001", "Avery");
        student2 = student(52L, "CS26002", "Jordan");
    }

    @Test
    void savesBulkMarksForEligibleStudents() {
        when(assessmentRepository.findByIdForUpdate(40L)).thenReturn(Optional.of(assessment));
        stubRoster();
        when(marksRepository.findByAssessment_IdAndStudent_Id(40L, 51L)).thenReturn(Optional.empty());
        when(marksRepository.findByAssessment_IdAndStudent_Id(40L, 52L)).thenReturn(Optional.empty());
        when(assignmentRepository.findByStudent_IdAndClassSection_IdAndAcademicYearAndActiveTrue(51L, 20L, "2026-2027"))
                .thenReturn(Optional.of(assignment(student1)));
        when(assignmentRepository.findByStudent_IdAndClassSection_IdAndAcademicYearAndActiveTrue(52L, 20L, "2026-2027"))
                .thenReturn(Optional.of(assignment(student2)));
        when(marksRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        var saved = service.saveMarks(40L, request(mark(51L, "15.5"), mark(52L, "18")), "faculty@example.com");

        assertEquals(2, saved.size());
        assertEquals(new BigDecimal("15.5"), saved.getFirst().obtainedMarks());
        verify(marksRepository).saveAllAndFlush(anyList());
    }

    @Test
    void rejectsMarksAboveMaximumAndUnauthorizedFaculty() {
        when(assessmentRepository.findByIdForUpdate(40L)).thenReturn(Optional.of(assessment));
        stubRoster();
        var tooHigh = assertThrows(ResponseStatusException.class,
                () -> service.saveMarks(40L, request(mark(51L, "20.01")), "faculty@example.com"));
        assertEquals(400, tooHigh.getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.saveMarks(40L, request(mark(51L, "10")), "other@example.com"))
                .getStatusCode().value());
        verify(marksRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void updatesAnExistingMarkWhileAssessmentIsHidden() {
        StudentMarks existing = new StudentMarks();
        ReflectionTestUtils.setField(existing, "id", 90L);
        existing.setAssessment(assessment);
        existing.setStudent(student1);
        existing.setObtainedMarks(new BigDecimal("12"));
        when(assessmentRepository.findByIdForUpdate(40L)).thenReturn(Optional.of(assessment));
        stubRoster();
        when(marksRepository.findByAssessment_IdAndStudent_Id(40L, 51L)).thenReturn(Optional.of(existing));
        when(marksRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        var saved = service.saveMarks(40L, request(mark(51L, "17.25")), "faculty@example.com");

        assertEquals(90L, saved.getFirst().markId());
        assertEquals(new BigDecimal("17.25"), saved.getFirst().obtainedMarks());
    }

    @Test
    void refusesEditingPublishedMarksAndCanHideThemAgain() {
        assessment.setPublished(true);
        when(assessmentRepository.findByIdForUpdate(40L)).thenReturn(Optional.of(assessment));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.saveMarks(40L, request(mark(51L, "10")), "faculty@example.com"))
                .getStatusCode().value());
        assertEquals(false, service.setPublished(40L, false, "faculty@example.com"));
        verify(assessmentRepository).saveAndFlush(assessment);
    }

    @Test
    void studentResponseUsesOnlyIdentityScopedPublishedMarks() {
        assessment.setPublished(true);
        StudentMarks mark = new StudentMarks();
        mark.setAssessment(assessment);
        mark.setStudent(student1);
        mark.setObtainedMarks(new BigDecimal("15"));
        when(marksRepository.findByStudent_User_EmailIgnoreCaseAndAssessment_PublishedTrue("student@example.com"))
                .thenReturn(List.of(mark));

        var result = service.getMyPublishedMarks("student@example.com");

        assertEquals(true, result.hasPublishedMarks());
        assertEquals(1, result.marks().size());
        assertEquals(new BigDecimal("75.00"), result.marks().getFirst().percentage());
    }

    private void stubRoster() {
        when(assessmentService.eligibleStudents(40L, "faculty@example.com", false)).thenReturn(List.of(
                new EligibleStudentResponse(51L, "CS26001", "Avery", "avery@example.com"),
                new EligibleStudentResponse(52L, "CS26002", "Jordan", "jordan@example.com")));
    }

    private BulkStudentMarksRequest request(StudentMarkEntryRequest... entries) {
        return new BulkStudentMarksRequest(List.of(entries));
    }

    private StudentMarkEntryRequest mark(Long studentId, String value) {
        return new StudentMarkEntryRequest(studentId, new BigDecimal(value), null);
    }

    private StudentClassAssignment assignment(Student student) {
        StudentClassAssignment assignment = new StudentClassAssignment();
        assignment.setStudent(student);
        assignment.setClassSection(assessment.getClassSection());
        assignment.setAcademicYear("2026-2027");
        return assignment;
    }

    private Student student(Long id, String enrollment, String name) {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", id);
        student.setEnrollmentNumber(enrollment);
        student.setUser(new User(name, name.toLowerCase() + "@example.com", "hash", Role.STUDENT));
        return student;
    }
}

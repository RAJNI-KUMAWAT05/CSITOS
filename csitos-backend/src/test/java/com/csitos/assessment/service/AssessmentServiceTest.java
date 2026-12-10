package com.csitos.assessment.service;

import com.csitos.assessment.dto.AssessmentRequest;
import com.csitos.assessment.entity.AssessmentType;
import com.csitos.assessment.repository.AssessmentRepository;
import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.entity.StudentClassAssignment;
import com.csitos.classroom.repository.ClassSectionRepository;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.student.entity.Student;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import com.csitos.subject.repository.SubjectRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssessmentServiceTest {
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ClassSectionRepository classRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private FacultyRepository facultyRepository;
    @Mock private FacultySubjectRepository facultySubjectRepository;
    @Mock private StudentClassAssignmentRepository studentAssignmentRepository;
    @InjectMocks private AssessmentService service;

    private Faculty faculty;
    private Subject subject;
    private ClassSection classSection;

    @BeforeEach
    void setUp() {
        User user = new User("Faculty One", "faculty@example.com", "hash", Role.FACULTY);
        faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", 7L);
        faculty.setUser(user);

        subject = new Subject();
        ReflectionTestUtils.setField(subject, "id", 3L);
        subject.setSubjectCode("CS101");
        subject.setSubjectName("Programming");
        subject.setSubjectType(SubjectType.THEORY);
        subject.setSemester(1);
        subject.setCredits(new BigDecimal("3.00"));
        subject.setActive(true);

        classSection = new ClassSection();
        ReflectionTestUtils.setField(classSection, "id", 4L);
        classSection.setClassName("CI-1");
        classSection.setAcademicYear("2026-2027");
        classSection.setSemester(1);
        classSection.setFacultyInCharge(faculty);
    }

    @Test
    void createsUnpublishedAssessmentForAssignedFacultyClassAndSubject() {
        when(classRepository.findById(4L)).thenReturn(Optional.of(classSection));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(facultyRepository.findByUser_Email("faculty@example.com")).thenReturn(Optional.of(faculty));
        when(facultySubjectRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                7L, 3L, "2026-2027", 1)).thenReturn(true);
        when(assessmentRepository.existsByClassSection_IdAndSubject_IdAndAcademicYearAndSemesterAndAssessmentNameIgnoreCase(
                4L, 3L, "2026-2027", 1, "MST 1")).thenReturn(false);
        when(assessmentRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(request(), "faculty@example.com", false);

        assertEquals("CI-1", result.className());
        assertEquals("CS101", result.subjectCode());
        assertEquals(false, result.published());
    }

    @Test
    void rejectsFacultyWithoutMatchingSubjectAssignment() {
        when(classRepository.findById(4L)).thenReturn(Optional.of(classSection));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(facultyRepository.findByUser_Email("faculty@example.com")).thenReturn(Optional.of(faculty));
        when(facultySubjectRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                7L, 3L, "2026-2027", 1)).thenReturn(false);

        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.create(request(), "faculty@example.com", false)).getStatusCode().value());
        verify(assessmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void preventsDuplicateAssessmentForPeriodAndName() {
        when(classRepository.findById(4L)).thenReturn(Optional.of(classSection));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(facultyRepository.findByUser_Email("faculty@example.com")).thenReturn(Optional.of(faculty));
        when(facultySubjectRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                7L, 3L, "2026-2027", 1)).thenReturn(true);
        when(assessmentRepository.existsByClassSection_IdAndSubject_IdAndAcademicYearAndSemesterAndAssessmentNameIgnoreCase(
                4L, 3L, "2026-2027", 1, "MST 1")).thenReturn(true);

        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.create(request(), "faculty@example.com", false)).getStatusCode().value());
        verify(assessmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void createsCustomAssessmentNameWithoutATypeRestriction() {
        when(classRepository.findById(4L)).thenReturn(Optional.of(classSection));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(facultyRepository.findByUser_Email("faculty@example.com")).thenReturn(Optional.of(faculty));
        when(facultySubjectRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                7L, 3L, "2026-2027", 1)).thenReturn(true);
        when(assessmentRepository.existsByClassSection_IdAndSubject_IdAndAcademicYearAndSemesterAndAssessmentNameIgnoreCase(
                4L, 3L, "2026-2027", 1, "Unit Test 1")).thenReturn(false);
        when(assessmentRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var request = new AssessmentRequest(null, "2026-2027", 1, new BigDecimal("25"),
                4L, 3L, null, "  Unit Test 1  ", "First unit test", null);

        var result = service.create(request, "faculty@example.com", false);

        assertEquals("Unit Test 1", result.assessmentName());
        assertEquals(AssessmentType.INTERNAL_ASSESSMENT, result.assessmentType());
        assertEquals("First unit test", result.description());
    }

    @Test
    void returnsOnlyActiveClassYearRosterAndBlocksAnotherFaculty() {
        var assessment = serviceAssessment();
        when(assessmentRepository.findById(10L)).thenReturn(Optional.of(assessment));
        Student student = new Student();
        student.setEnrollmentNumber("CS26001");
        student.setUser(new User("Student One", "student@example.com", "hash", Role.STUDENT));
        StudentClassAssignment assignment = new StudentClassAssignment();
        assignment.setStudent(student);
        when(studentAssignmentRepository.findByClassSection_IdAndAcademicYearAndActiveTrueOrderByStudent_EnrollmentNumberAsc(
                4L, "2026-2027")).thenReturn(List.of(assignment));

        assertEquals("CS26001", service.eligibleStudents(10L, "faculty@example.com", false)
                .getFirst().enrollmentNumber());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.eligibleStudents(10L, "other@example.com", false)).getStatusCode().value());
    }

    private AssessmentRequest request() {
        return new AssessmentRequest(AssessmentType.MST_1, " 2026-2027 ", 1,
                new BigDecimal("20"), 4L, 3L, null);
    }

    private com.csitos.assessment.entity.Assessment serviceAssessment() {
        var assessment = new com.csitos.assessment.entity.Assessment();
        ReflectionTestUtils.setField(assessment, "id", 10L);
        assessment.setClassSection(classSection);
        assessment.setSubject(subject);
        assessment.setFaculty(faculty);
        assessment.setAcademicYear("2026-2027");
        assessment.setSemester(1);
        return assessment;
    }
}

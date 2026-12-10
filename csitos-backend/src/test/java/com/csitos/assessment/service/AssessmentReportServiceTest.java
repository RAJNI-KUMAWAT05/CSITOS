package com.csitos.assessment.service;

import com.csitos.assessment.dto.AssessmentResponse;
import com.csitos.assessment.dto.EligibleStudentResponse;
import com.csitos.assessment.entity.AssessmentType;
import com.csitos.assessment.entity.StudentMarks;
import com.csitos.assessment.repository.StudentMarksRepository;
import com.csitos.student.entity.Student;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssessmentReportServiceTest {
    @Mock private AssessmentService assessmentService;
    @Mock private StudentMarksRepository marksRepository;
    @InjectMocks private AssessmentReportService service;

    @Test
    void appliesStudentSearchAndMarksFiltersAndCalculatesClassStatistics() {
        var assessment = new AssessmentResponse(40L, AssessmentType.MST_1, "2026-2027", 1,
                new BigDecimal("20"), 20L, "CI-1", 30L, "CS101", "Programming",
                10L, "Faculty", false, null, null);
        when(assessmentService.list("faculty@example.com", false)).thenReturn(List.of(assessment));
        when(assessmentService.eligibleStudents(40L, "faculty@example.com", false)).thenReturn(List.of(
                new EligibleStudentResponse(51L, "CS26001", "Avery", "avery@example.com"),
                new EligibleStudentResponse(52L, "CS26002", "Jordan", "jordan@example.com")));
        when(marksRepository.findByAssessment_Id(40L)).thenReturn(List.of(mark(51L, "15"), mark(52L, "8")));

        var result = service.report("faculty@example.com", 20L, 30L, "2026-2027", 1,
                AssessmentType.MST_1, new BigDecimal("10"), null, null, null,
                "avery", "desc", new BigDecimal("14"), null, null, null, 1);

        assertEquals(1, result.rows().size());
        assertEquals("Avery", result.rows().getFirst().studentName());
        assertEquals(new BigDecimal("15.00"), result.averageMarks());
        assertEquals(new BigDecimal("15"), result.highestMarks());
        assertEquals(new BigDecimal("15"), result.lowestMarks());
        assertEquals(1, result.studentsAboveThreshold());
        assertEquals(1, result.topCount());
    }

    private StudentMarks mark(Long studentId, String value) {
        Student student = new Student();
        org.springframework.test.util.ReflectionTestUtils.setField(student, "id", studentId);
        student.setEnrollmentNumber("CS" + studentId);
        student.setUser(new User("Student " + studentId, "student" + studentId + "@example.com", "hash", Role.STUDENT));
        StudentMarks marks = new StudentMarks();
        marks.setStudent(student);
        marks.setObtainedMarks(new BigDecimal(value));
        return marks;
    }
}

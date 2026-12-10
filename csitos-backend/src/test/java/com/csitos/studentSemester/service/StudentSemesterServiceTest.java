package com.csitos.studentSemester.service;

import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.studentSemester.dto.StudentSemesterRequest;
import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentSemesterServiceTest {
    private static final String HISTORY_CONSTRAINT = "uk_student_semester_history";
    private static final String CURRENT_CONSTRAINT = "uq_student_semesters_one_current_per_student";
    @Mock private StudentSemesterRepository assignmentRepository;
    @Mock private StudentRepository studentRepository;
    @InjectMocks private StudentSemesterService service;

    private Student student;

    @BeforeEach
    void setUp() {
        User user = new User("Student One", "student@example.com", "hash", Role.STUDENT);
        ReflectionTestUtils.setField(user, "id", 14L);
        student = new Student();
        ReflectionTestUtils.setField(student, "id", 6L);
        student.setEnrollmentNumber("ENR-006");
        student.setUser(user);
    }

    @Test
    void createsCurrentAssignmentWithNormalizedYear() {
        stubStudentLock();
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 1))
                .thenReturn(false);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.empty());
        when(assignmentRepository.saveAndFlush(any(StudentSemester.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.assignStudentToSemester(request(" 2026-2027 ", 1, LocalDate.of(2026, 8, 1)));
        assertEquals("2026-2027", response.academicYear());
        assertEquals(StudentSemesterStatus.CURRENT, response.status());
        assertEquals("ENR-006", response.enrollmentNumber());
    }

    @Test
    void missingStudentReturns404() {
        when(studentRepository.findByIdForUpdate(6L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2027", 1, LocalDate.now())))
                .getStatusCode().value());
    }

    @Test
    void invalidYearSemesterAndMissingEnrollmentDateReturn400() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2028", 1, LocalDate.now())))
                .getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2027", 9, LocalDate.now())))
                .getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2027", 1, null)))
                .getStatusCode().value());
    }

    @Test
    void rejectsDuplicateHistoryAndExistingCurrentAssignment() {
        stubStudentLock();
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 1))
                .thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2027", 1, LocalDate.now())))
                .getStatusCode().value());

        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 2))
                .thenReturn(false);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(assignment(1L, 1, "2026-2027", StudentSemesterStatus.CURRENT)));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2027", 2, LocalDate.now())))
                .getStatusCode().value());
    }

    @Test
    void databaseDuplicateConstraintReturns409() {
        stubStudentLock();
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 1))
                .thenReturn(false);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.empty());
        var cause = new ConstraintViolationException("duplicate",
                new java.sql.SQLException("duplicate", "23505"), HISTORY_CONSTRAINT);
        when(assignmentRepository.saveAndFlush(any(StudentSemester.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate", cause));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2027", 1, LocalDate.now())))
                .getStatusCode().value());
    }

    @Test
    void databaseCurrentAssignmentConstraintReturns409() {
        stubStudentLock();
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 1))
                .thenReturn(false);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.empty());
        var cause = new ConstraintViolationException("duplicate current assignment",
                new java.sql.SQLException("duplicate", "23505"), CURRENT_CONSTRAINT);
        when(assignmentRepository.saveAndFlush(any(StudentSemester.class)))
                .thenThrow(new DataIntegrityViolationException("constraint", cause));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.assignStudentToSemester(request("2026-2027", 1, LocalDate.now())))
                .getStatusCode().value());
    }

    @Test
    void listsHistoryAndReturns404ForMissingAssignment() {
        StudentSemester assignment = assignment(1L, 1, "2026-2027", StudentSemesterStatus.CURRENT);
        when(assignmentRepository.findAll()).thenReturn(List.of(assignment));
        when(studentRepository.findById(6L)).thenReturn(Optional.of(student));
        when(assignmentRepository.findByStudent_IdOrderByAcademicYearDescSemesterAsc(6L))
                .thenReturn(List.of(assignment));
        when(assignmentRepository.findByAcademicYearOrderBySemesterAsc("2026-2027"))
                .thenReturn(List.of(assignment));
        when(assignmentRepository.findBySemesterOrderByAcademicYearDesc(1)).thenReturn(List.of(assignment));
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(assignment));
        when(assignmentRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(1, service.getAllAssignments().size());
        assertEquals(1, service.getAssignmentsByStudent(6L, "admin@example.com", true).size());
        assertEquals(1, service.getAssignmentsByAcademicYear("2026-2027", "admin@example.com", true).size());
        assertEquals(1, service.getAssignmentsBySemester(1, "admin@example.com", true).size());
        assertEquals(1L, service.getCurrentAssignmentByStudent(6L, "admin@example.com", true).id());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.getAssignmentById(99L, "admin@example.com", true)).getStatusCode().value());
    }

    @Test
    void statusTransitionsCurrentToCompletedOrWithdrawnAndRejectsTerminalTransition() {
        StudentSemester current = assignment(1L, 1, "2026-2027", StudentSemesterStatus.CURRENT);
        when(assignmentRepository.findStudentIdByAssignmentId(1L)).thenReturn(Optional.of(6L));
        when(assignmentRepository.findById(1L)).thenReturn(Optional.of(current));
        when(studentRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(student));
        when(assignmentRepository.saveAndFlush(current)).thenReturn(current);

        var completed = service.updateAssignmentStatus(1L, StudentSemesterStatus.COMPLETED);
        assertEquals(StudentSemesterStatus.COMPLETED, completed.status());
        current.setStatus(StudentSemesterStatus.CURRENT);
        var withdrawn = service.updateAssignmentStatus(1L, StudentSemesterStatus.WITHDRAWN);
        assertEquals(StudentSemesterStatus.WITHDRAWN, withdrawn.status());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.updateAssignmentStatus(1L, StudentSemesterStatus.COMPLETED))
                .getStatusCode().value());
    }

    @Test
    void promotesAndCompletesPreviousAssignment() {
        stubStudentLock();
        StudentSemester previous = assignment(1L, 1, "2026-2027", StudentSemesterStatus.CURRENT);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(previous));
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 2))
                .thenReturn(false);
        when(assignmentRepository.saveAndFlush(any(StudentSemester.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.promoteStudentToNextSemester(6L, null);
        assertEquals(StudentSemesterStatus.COMPLETED, previous.getStatus());
        assertEquals(2, response.semester());
        assertEquals(StudentSemesterStatus.CURRENT, response.status());
        assertEquals("2026-2027", response.academicYear());
        verify(assignmentRepository).saveAndFlush(previous);
    }

    @Test
    void semesterEightCannotBePromotedAndFailedCreationThrowsForTransactionRollback() {
        stubStudentLock();
        StudentSemester semesterEight = assignment(8L, 8, "2026-2027", StudentSemesterStatus.CURRENT);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(semesterEight));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.promoteStudentToNextSemester(6L, null)).getStatusCode().value());

        StudentSemester previous = assignment(1L, 1, "2026-2027", StudentSemesterStatus.CURRENT);
        when(assignmentRepository.findByStudent_IdAndStatus(6L, StudentSemesterStatus.CURRENT))
                .thenReturn(Optional.of(previous));
        when(assignmentRepository.existsByStudent_IdAndAcademicYearAndSemester(6L, "2026-2027", 2))
                .thenReturn(false);
        when(assignmentRepository.saveAndFlush(any(StudentSemester.class))).thenAnswer(invocation -> {
            StudentSemester value = invocation.getArgument(0);
            if (value != previous) {
                throw new DataIntegrityViolationException("next assignment failed");
            }
            return value;
        });
        assertThrows(ResponseStatusException.class, () -> service.promoteStudentToNextSemester(6L, null));
        // The service method is transactional; a runtime failure while flushing the new row rolls back
        // the earlier completion update in the database.
        verify(assignmentRepository).saveAndFlush(previous);
    }

    @Test
    void studentCannotReadAnotherStudentsAssignment() {
        StudentSemester assignment = assignment(1L, 1, "2026-2027", StudentSemesterStatus.CURRENT);
        when(assignmentRepository.findById(1L)).thenReturn(Optional.of(assignment));
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.getAssignmentById(1L, "other@example.com", false)).getStatusCode().value());
    }

    @Test
    void deletionRemovesOnlyAssignmentAndMissingDeletionReturns404() {
        when(assignmentRepository.findStudentIdByAssignmentId(1L)).thenReturn(Optional.of(6L));
        stubStudentLock();
        StudentSemester assignment = assignment(1L, 1, "2026-2027", StudentSemesterStatus.COMPLETED);
        when(assignmentRepository.findById(1L)).thenReturn(Optional.of(assignment));
        service.deleteAssignment(1L);
        verify(assignmentRepository).delete(assignment);
        verify(studentRepository).findByIdForUpdate(6L);
        verify(studentRepository, org.mockito.Mockito.never()).delete(any(Student.class));

        when(assignmentRepository.findStudentIdByAssignmentId(99L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.deleteAssignment(99L)).getStatusCode().value());
    }

    private void stubStudentLock() {
        when(studentRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(student));
    }

    private StudentSemesterRequest request(String year, int semester, LocalDate enrollmentDate) {
        StudentSemesterRequest request = new StudentSemesterRequest();
        request.setStudentId(6L);
        request.setAcademicYear(year);
        request.setSemester(semester);
        request.setEnrollmentDate(enrollmentDate);
        return request;
    }

    private StudentSemester assignment(Long id, int semester, String year, StudentSemesterStatus status) {
        StudentSemester assignment = new StudentSemester();
        ReflectionTestUtils.setField(assignment, "id", id);
        assignment.setStudent(student);
        assignment.setAcademicYear(year);
        assignment.setSemester(semester);
        assignment.setEnrollmentDate(LocalDate.of(2026, 8, 1));
        assignment.setStatus(status);
        return assignment;
    }
}

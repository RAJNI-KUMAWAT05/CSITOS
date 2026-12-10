package com.csitos.facultySubject.service;

import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.facultySubject.dto.FacultySubjectRequest;
import com.csitos.facultySubject.entity.FacultySubject;
import com.csitos.facultySubject.repository.FacultySubjectRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import java.math.BigDecimal;
import java.sql.SQLException;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FacultySubjectServiceTest {
    private static final String UNIQUE_CONSTRAINT = "uk_faculty_subject_year_semester";
    @Mock private FacultySubjectRepository assignmentRepository;
    @Mock private FacultyRepository facultyRepository;
    @Mock private SubjectRepository subjectRepository;
    @InjectMocks private FacultySubjectService service;

    private Faculty faculty;
    private Subject subject;

    @BeforeEach
    void setUp() {
        User user = new User("Faculty One", "faculty@example.com", "hash", Role.FACULTY);
        ReflectionTestUtils.setField(user, "id", 11L);
        faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", 7L);
        faculty.setEmployeeId("FAC-007");
        faculty.setUser(user);

        subject = new Subject();
        ReflectionTestUtils.setField(subject, "id", 3L);
        subject.setSubjectCode("CS101");
        subject.setSubjectName("Programming");
        subject.setSubjectType(SubjectType.THEORY);
        subject.setSemester(1);
        subject.setCredits(new BigDecimal("3.00"));
        subject.setActive(true);
    }

    @Test
    void assignsExistingFacultyAndSubject() {
        stubValidAssignment(false);
        when(assignmentRepository.saveAndFlush(any(FacultySubject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        var response = service.assignSubject(request(" 2026-2027 ", 1));
        assertEquals(7L, response.facultyId());
        assertEquals("Faculty One", response.facultyName());
        assertEquals(3L, response.subjectId());
        assertEquals("CS101", response.subjectCode());
        assertEquals("2026-2027", response.academicYear());
        assertEquals(1, response.semester());
    }

    @Test
    void missingFacultyAndSubjectReturn404() {
        when(facultyRepository.findById(7L)).thenReturn(Optional.empty(), Optional.of(faculty));
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.assignSubject(request("2026-2027", 1))).getStatusCode().value());
        when(subjectRepository.findById(3L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.assignSubject(request("2026-2027", 1))).getStatusCode().value());
    }

    @Test
    void rejectsInactiveSubjectAndSemesterMismatch() {
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        subject.setActive(false);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.assignSubject(request("2026-2027", 1))).getStatusCode().value());
        subject.setActive(true);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.assignSubject(request("2026-2027", 2))).getStatusCode().value());
    }

    @Test
    void rejectsInvalidAcademicYearAndDuplicateAssignment() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.assignSubject(request("2026-2028", 1))).getStatusCode().value());
        stubValidAssignment(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.assignSubject(request("2026-2027", 1))).getStatusCode().value());
    }

    @Test
    void concurrentUniqueConstraintViolationReturns409() {
        stubValidAssignment(false);
        SQLException sqlException = new SQLException("duplicate", "23505");
        ConstraintViolationException violation =
                new ConstraintViolationException("duplicate", sqlException, UNIQUE_CONSTRAINT);
        when(assignmentRepository.saveAndFlush(any(FacultySubject.class)))
                .thenThrow(new DataIntegrityViolationException("constraint", violation));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.assignSubject(request("2026-2027", 1))).getStatusCode().value());
    }

    @Test
    void missingAssignmentReturns404AndDeleteOnlyRemovesAssignment() {
        when(assignmentRepository.findById(99L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.getAssignmentById(99L, "admin@example.com", true)).getStatusCode().value());

        FacultySubject assignment = assignment(faculty, subject, "2026-2027");
        when(assignmentRepository.findById(5L)).thenReturn(Optional.of(assignment));
        service.deleteAssignment(5L);
        verify(assignmentRepository).delete(assignment);
        verify(facultyRepository, never()).delete(any(Faculty.class));
        verify(subjectRepository, never()).delete(any(Subject.class));
    }

    @Test
    void facultyCanOnlyReadAssignmentsAssociatedWithItsPrincipalEmail() {
        when(assignmentRepository.findById(5L)).thenReturn(Optional.of(assignment(faculty, subject, "2026-2027")));
        assertEquals(5L, service.getAssignmentById(5L, "faculty@example.com", false).id());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.getAssignmentById(5L, "other@example.com", false)).getStatusCode().value());
    }

    @Test
    void readsAssignmentCollections() {
        FacultySubject assignment = assignment(faculty, subject, "2026-2027");
        when(assignmentRepository.findAllByOrderByAcademicYearDescSemesterAsc()).thenReturn(List.of(assignment));
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(assignmentRepository.findByFaculty_IdOrderByAcademicYearDescSemesterAsc(7L)).thenReturn(List.of(assignment));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(assignmentRepository.findBySubject_IdOrderByAcademicYearDescSemesterAsc(3L)).thenReturn(List.of(assignment));
        when(assignmentRepository.findByAcademicYearOrderBySemesterAsc("2026-2027")).thenReturn(List.of(assignment));
        when(assignmentRepository.findByFaculty_IdAndAcademicYearOrderBySemesterAsc(7L, "2026-2027"))
                .thenReturn(List.of(assignment));
        when(facultyRepository.findByUser_Email("faculty@example.com")).thenReturn(Optional.of(faculty));

        assertEquals(1, service.getAllAssignments().size());
        assertEquals(1, service.getAssignmentsByFaculty(7L, "admin@example.com", true).size());
        assertEquals(1, service.getAssignmentsBySubject(3L, "faculty@example.com", false).size());
        assertEquals(1, service.getAssignmentsByAcademicYear("2026-2027", "admin@example.com", true).size());
        assertEquals(1, service.getAssignmentsByAcademicYear("2026-2027", "faculty@example.com", false).size());
        assertEquals(1, service.getFacultyAssignmentsByAcademicYear(
                7L, "2026-2027", "faculty@example.com", false).size());
    }

    private void stubValidAssignment(boolean duplicate) {
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(assignmentRepository.existsByFaculty_IdAndSubject_IdAndAcademicYearAndSemester(
                7L, 3L, "2026-2027", 1)).thenReturn(duplicate);
    }

    private FacultySubjectRequest request(String year, int semester) {
        FacultySubjectRequest request = new FacultySubjectRequest();
        request.setFacultyId(7L);
        request.setSubjectId(3L);
        request.setAcademicYear(year);
        request.setSemester(semester);
        return request;
    }

    private FacultySubject assignment(Faculty faculty, Subject subject, String year) {
        FacultySubject assignment = new FacultySubject();
        ReflectionTestUtils.setField(assignment, "id", 5L);
        assignment.setFaculty(faculty);
        assignment.setSubject(subject);
        assignment.setAcademicYear(year);
        assignment.setSemester(1);
        return assignment;
    }
}

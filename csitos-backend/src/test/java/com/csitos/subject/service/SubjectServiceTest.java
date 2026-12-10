package com.csitos.subject.service;

import com.csitos.subject.dto.SubjectRequest;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import com.csitos.subject.repository.SubjectRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubjectServiceTest {
    @Mock private SubjectRepository subjectRepository;
    @InjectMocks private SubjectService subjectService;

    @Test
    void createsSubjectAndNormalizesCode() {
        when(subjectRepository.existsBySubjectCode("CS101")).thenReturn(false);
        when(subjectRepository.saveAndFlush(any(Subject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = subjectService.createSubject(request(" cs101 ", 1, "3.00"));
        assertEquals("CS101", response.subjectCode());
        assertEquals("Programming", response.subjectName());
        assertEquals(SubjectType.THEORY, response.subjectType());
        assertEquals(true, response.active());
    }

    @Test
    void duplicateCodeReturns409() {
        when(subjectRepository.existsBySubjectCode("CS101")).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> subjectService.createSubject(request("cs101", 1, "3")))
                .getStatusCode().value());
    }

    @Test
    void updatesSubjectAndRejectsDuplicateCode() {
        Subject existing = subject("CS101", 1, true);
        when(subjectRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(subjectRepository.existsBySubjectCodeAndIdNot("CS202", 1L)).thenReturn(false);
        when(subjectRepository.saveAndFlush(any(Subject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        assertEquals("CS202", subjectService.updateSubject(1L,
                request("cs202", 2, "4")).subjectCode());

        when(subjectRepository.existsBySubjectCodeAndIdNot("CS303", 1L)).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> subjectService.updateSubject(1L, request("CS303", 2, "4")))
                .getStatusCode().value());
    }

    @Test
    void missingSubjectReturns404() {
        when(subjectRepository.findById(9L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> subjectService.getSubjectById(9L)).getStatusCode().value());
    }

    @Test
    void listsAllAndSemesterSubjects() {
        Subject subject = subject("CS101", 1, true);
        when(subjectRepository.findAll()).thenReturn(List.of(subject));
        when(subjectRepository.findBySemesterOrderBySubjectCodeAsc(1)).thenReturn(List.of(subject));
        when(subjectRepository.findBySemesterAndActiveTrueOrderBySubjectCodeAsc(1)).thenReturn(List.of(subject));
        assertEquals(1, subjectService.getAllSubjects().size());
        assertEquals(1, subjectService.getSubjectsBySemester(1).size());
        assertEquals(1, subjectService.getActiveSubjectsBySemester(1).size());
        verify(subjectRepository).findBySemesterAndActiveTrueOrderBySubjectCodeAsc(1);
    }

    @Test
    void invalidSemesterAndCreditsReturn400() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> subjectService.getSubjectsBySemester(9)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> subjectService.createSubject(request("CS101", 1, "0")))
                .getStatusCode().value());
    }

    @Test
    void statusCanBeDeactivatedAndReactivatedWithoutChangingOtherFields() {
        Subject existing = subject("CS101", 3, true);
        existing.setSubjectName("Data Structures");
        existing.setDescription("Algorithms and structures");
        when(subjectRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(subjectRepository.saveAndFlush(any(Subject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var deactivated = subjectService.updateSubjectStatus(1L, false);
        assertEquals(false, deactivated.active());
        assertEquals("CS101", deactivated.subjectCode());
        assertEquals("Data Structures", deactivated.subjectName());
        assertEquals(3, deactivated.semester());
        assertEquals("Algorithms and structures", deactivated.description());

        var reactivated = subjectService.updateSubjectStatus(1L, true);
        assertEquals(true, reactivated.active());
        assertEquals("CS101", reactivated.subjectCode());
        assertEquals("Data Structures", reactivated.subjectName());
    }

    @Test
    void missingSubjectStatusTargetReturns404() {
        when(subjectRepository.findById(88L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> subjectService.updateSubjectStatus(88L, false)).getStatusCode().value());
    }

    private SubjectRequest request(String code, int semester, String credits) {
        SubjectRequest request = new SubjectRequest();
        request.setSubjectCode(code);
        request.setSubjectName(" Programming ");
        request.setSubjectType(SubjectType.THEORY);
        request.setSemester(semester);
        request.setCredits(new BigDecimal(credits));
        request.setDescription("Introductory subject");
        return request;
    }

    private Subject subject(String code, int semester, boolean active) {
        Subject subject = new Subject();
        subject.setSubjectCode(code);
        subject.setSubjectName("Programming");
        subject.setSubjectType(SubjectType.THEORY);
        subject.setSemester(semester);
        subject.setCredits(new BigDecimal("3.00"));
        subject.setActive(active);
        return subject;
    }
}

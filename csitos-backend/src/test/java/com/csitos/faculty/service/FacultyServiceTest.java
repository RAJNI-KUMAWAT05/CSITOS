package com.csitos.faculty.service;

import com.csitos.faculty.dto.FacultyRequest;
import com.csitos.faculty.dto.FacultyUpdateRequest;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FacultyServiceTest {
    @Mock private FacultyRepository facultyRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private FacultyService facultyService;

    private User facultyUser;
    private Faculty faculty;

    @BeforeEach
    void setUp() {
        facultyUser = user(22L, Role.FACULTY);
        faculty = faculty(7L, facultyUser);
    }

    @Test
    void createsFacultyProfileAndNormalizesEmployeeId() {
        when(facultyRepository.existsByEmployeeIdIgnoreCase("FAC-001")).thenReturn(false);
        when(userRepository.findById(22L)).thenReturn(Optional.of(facultyUser));
        when(facultyRepository.existsByUser_Id(22L)).thenReturn(false);
        when(facultyRepository.saveAndFlush(any(Faculty.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = facultyService.createFaculty(request(" fac-001 ", 22L));

        assertEquals("FAC-001", response.employeeId());
        assertEquals("Faculty Member", response.fullName());
        assertEquals("faculty@example.com", response.email());
        assertEquals("Assistant Professor", response.designation());
        assertEquals(LocalDate.of(2020, 6, 1), response.joiningDate());
    }

    @Test
    void rejectsStudentUser() {
        when(facultyRepository.existsByEmployeeIdIgnoreCase("FAC-001")).thenReturn(false);
        when(userRepository.findById(22L)).thenReturn(Optional.of(user(22L, Role.STUDENT)));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> facultyService.createFaculty(request("FAC-001", 22L))).getStatusCode().value());
    }

    @Test
    void missingUserReturns404() {
        when(facultyRepository.existsByEmployeeIdIgnoreCase("FAC-001")).thenReturn(false);
        when(userRepository.findById(22L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> facultyService.createFaculty(request("FAC-001", 22L))).getStatusCode().value());
    }

    @Test
    void duplicateEmployeeIdReturns409() {
        when(facultyRepository.existsByEmployeeIdIgnoreCase("FAC-001")).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> facultyService.createFaculty(request("fac-001", 22L))).getStatusCode().value());
    }

    @Test
    void alreadyLinkedUserReturns409() {
        when(facultyRepository.existsByEmployeeIdIgnoreCase("FAC-001")).thenReturn(false);
        when(userRepository.findById(22L)).thenReturn(Optional.of(facultyUser));
        when(facultyRepository.existsByUser_Id(22L)).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> facultyService.createFaculty(request("FAC-001", 22L))).getStatusCode().value());
    }

    @Test
    void retrievesFacultyProfileById() {
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        var response = facultyService.getFacultyById(7L);
        assertEquals(7L, response.id());
        assertEquals("faculty@example.com", response.email());
    }

    @Test
    void gettingMissingFacultyProfileReturns404() {
        when(facultyRepository.findById(99L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> facultyService.getFacultyById(99L)).getStatusCode().value());
    }

    @Test
    void updatesFacultyProfile() {
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(facultyRepository.existsByEmployeeIdIgnoreCaseAndIdNot("FAC-002", 7L)).thenReturn(false);
        when(facultyRepository.saveAndFlush(any(Faculty.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        FacultyUpdateRequest request = updateRequest("fac-002");
        request.setDesignation("Associate Professor");
        var response = facultyService.updateFaculty(7L, request);
        assertEquals("FAC-002", response.employeeId());
        assertEquals("Associate Professor", response.designation());
        assertEquals(facultyUser, faculty.getUser());
        verify(userRepository, never()).findById(any());
    }

    @Test
    void duplicateEmployeeIdDuringUpdateReturns409() {
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(facultyRepository.existsByEmployeeIdIgnoreCaseAndIdNot("FAC-002", 7L)).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> facultyService.updateFaculty(7L, updateRequest("FAC-002")))
                .getStatusCode().value());
    }

    @Test
    void updatingMissingFacultyProfileReturns404() {
        when(facultyRepository.findById(99L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> facultyService.updateFaculty(99L, updateRequest("FAC-002")))
                .getStatusCode().value());
    }

    @Test
    void deletesProfileWithoutDeletingLinkedUser() {
        when(facultyRepository.findById(7L)).thenReturn(Optional.of(faculty));
        facultyService.deleteFaculty(7L);
        verify(facultyRepository).delete(faculty);
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void deletingMissingFacultyProfileReturns404() {
        when(facultyRepository.findById(99L)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> facultyService.deleteFaculty(99L)).getStatusCode().value());
    }

    @Test
    void listsFacultyProfiles() {
        when(facultyRepository.findAllByOrderByEmployeeIdAsc()).thenReturn(List.of(faculty));
        assertEquals(1, facultyService.getAllFaculty().size());
    }

    private FacultyRequest request(String employeeId, Long userId) {
        FacultyRequest request = new FacultyRequest();
        request.setEmployeeId(employeeId);
        request.setDesignation("Assistant Professor");
        request.setSpecialization("Networks");
        request.setPhoneNumber("1234567890");
        request.setJoiningDate(LocalDate.of(2020, 6, 1));
        request.setUserId(userId);
        return request;
    }

    private FacultyUpdateRequest updateRequest(String employeeId) {
        FacultyUpdateRequest request = new FacultyUpdateRequest();
        request.setEmployeeId(employeeId);
        request.setDesignation("Assistant Professor");
        request.setSpecialization("Networks");
        request.setPhoneNumber("1234567890");
        request.setJoiningDate(LocalDate.of(2020, 6, 1));
        return request;
    }

    private Faculty faculty(Long id, User user) {
        Faculty faculty = new Faculty();
        ReflectionTestUtils.setField(faculty, "id", id);
        faculty.setEmployeeId("FAC-001");
        faculty.setDesignation("Assistant Professor");
        faculty.setSpecialization("Networks");
        faculty.setPhoneNumber("1234567890");
        faculty.setJoiningDate(LocalDate.of(2020, 6, 1));
        faculty.setUser(user);
        return faculty;
    }

    private User user(Long id, Role role) {
        User user = new User("Faculty Member", "faculty@example.com", "secret-hash", role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}

package com.csitos.admin.service;

import com.csitos.admin.dto.FacultyAccountProvisionRequest;
import com.csitos.admin.dto.StudentAccountProvisionRequest;
import com.csitos.faculty.dto.FacultyResponse;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.faculty.service.FacultyService;
import com.csitos.student.dto.StudentResponse;
import com.csitos.student.repository.StudentRepository;
import com.csitos.student.service.StudentService;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountProvisioningServiceTest {
    @Test
    void adminProvisionedStudentAccountIsHashedAndLinkedThroughStudentService() {
        UserRepository users = mock(UserRepository.class);
        StudentRepository students = mock(StudentRepository.class);
        FacultyRepository faculty = mock(FacultyRepository.class);
        StudentService studentService = mock(StudentService.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        AccountProvisioningService service = new AccountProvisioningService(users, students, faculty,
                studentService, mock(FacultyService.class), encoder);
        when(users.existsByEmailIgnoreCase("new.student@example.com")).thenReturn(false);
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 42L);
            return user;
        });
        StudentResponse expected = mock(StudentResponse.class);
        when(studentService.createStudent(any())).thenReturn(expected);

        StudentAccountProvisionRequest request = new StudentAccountProvisionRequest(
                "New Student", "New.Student@example.com", "secure-password", "CS-042", 1,
                "2026-2027", null);
        StudentResponse result = service.createStudentAccount(request);

        assertEquals(expected, result);
        var userCaptor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(userCaptor.capture());
        assertEquals(Role.STUDENT, userCaptor.getValue().getRole());
        assertTrue(encoder.matches(request.password(), userCaptor.getValue().getPassword()));
        var studentRequestCaptor = org.mockito.ArgumentCaptor.forClass(com.csitos.student.dto.StudentRequest.class);
        verify(studentService).createStudent(studentRequestCaptor.capture());
        assertEquals(42L, studentRequestCaptor.getValue().getUserId());
    }

    @Test
    void facultyAccountCanLinkAnExistingFacultyUser() {
        UserRepository users = mock(UserRepository.class);
        FacultyService facultyService = mock(FacultyService.class);
        AccountProvisioningService service = new AccountProvisioningService(users,
                mock(StudentRepository.class), mock(FacultyRepository.class), mock(StudentService.class),
                facultyService, new BCryptPasswordEncoder());
        User user = new User("Faculty", "faculty@example.com", "hash", Role.FACULTY);
        ReflectionTestUtils.setField(user, "id", 9L);
        when(users.findById(9L)).thenReturn(Optional.of(user));
        FacultyResponse expected = mock(FacultyResponse.class);
        when(facultyService.createFaculty(any())).thenReturn(expected);

        FacultyResponse response = service.provisionFacultyAccount(new FacultyAccountProvisionRequest(
                9L, null, null, null, "EMP-9", "Lecturer", null, null, null));

        assertEquals(expected, response);
        var requestCaptor = org.mockito.ArgumentCaptor.forClass(com.csitos.faculty.dto.FacultyRequest.class);
        verify(facultyService).createFaculty(requestCaptor.capture());
        assertEquals(9L, requestCaptor.getValue().getUserId());
    }
}

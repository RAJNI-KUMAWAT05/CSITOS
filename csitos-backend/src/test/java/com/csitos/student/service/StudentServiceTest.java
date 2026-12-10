package com.csitos.student.service;

import com.csitos.student.dto.StudentRequest;
import com.csitos.student.dto.StudentResponse;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import com.csitos.config.DepartmentConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private StudentService studentService;

    private User studentUser;
    private Student student;

    @BeforeEach
    void setUp() {
        studentUser = new User("Test Student", "student@example.com", "hash", Role.STUDENT);
        ReflectionTestUtils.setField(studentUser, "id", 7L);
        student = createStudent(12L);
    }

    @Test
    void createsStudentAndReturnsDto() {
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("ENR-001")).thenReturn(false);
        when(userRepository.findById(7L)).thenReturn(Optional.of(studentUser));
        when(studentRepository.findByUser_Id(7L)).thenReturn(Optional.empty());
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StudentResponse response = studentService.createStudent(request(" enr-001 ", 7L));

        assertEquals("ENR-001", response.getEnrollmentNumber());
        assertEquals("student@example.com", response.getEmail());
        assertEquals(DepartmentConfiguration.NAME, response.getDepartmentName());
    }

    @Test
    void fetchesAllStudents() {
        when(studentRepository.findAllByOrderByEnrollmentNumberAsc()).thenReturn(List.of(student));

        List<StudentResponse> responses = studentService.getAllStudents();

        assertEquals(1, responses.size());
        assertEquals("ENR-001", responses.getFirst().getEnrollmentNumber());
    }

    @Test
    void fetchesStudentById() {
        when(studentRepository.findById(12L)).thenReturn(Optional.of(student));

        StudentResponse response = studentService.getStudentById(12L);

        assertEquals(12L, response.getId());
    }

    @Test
    void updatesStudentDetails() {
        when(studentRepository.findById(12L)).thenReturn(Optional.of(student));
        when(studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot("ENR-002", 12L)).thenReturn(false);
        when(userRepository.findById(7L)).thenReturn(Optional.of(studentUser));
        when(studentRepository.findByUser_Id(7L)).thenReturn(Optional.of(student));
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StudentResponse response = studentService.updateStudent(12L, request("ENR-002", 7L));

        assertEquals("ENR-002", response.getEnrollmentNumber());
        assertEquals(DepartmentConfiguration.NAME, response.getDepartmentName());
    }

    @Test
    void deletesStudent() {
        when(studentRepository.findById(12L)).thenReturn(Optional.of(student));

        studentService.deleteStudent(12L);

        verify(studentRepository).delete(student);
    }

    @Test
    void rejectsDuplicateEnrollmentNumber() {
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("ENR-001")).thenReturn(true);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> studentService.createStudent(request("ENR-001", 7L)));

        assertEquals(409, exception.getStatusCode().value());
    }

    @Test
    void rejectsInvalidUserAssociation() {
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("ENR-001")).thenReturn(false);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> studentService.createStudent(request("ENR-001", 99L)));

        assertEquals(400, exception.getStatusCode().value());
    }

    private Student createStudent(Long id) {
        Student savedStudent = new Student();
        ReflectionTestUtils.setField(savedStudent, "id", id);
        savedStudent.setEnrollmentNumber("ENR-001");
        savedStudent.setSemester(4);
        savedStudent.setAcademicYear("2025-2026");
        savedStudent.setUser(studentUser);
        return savedStudent;
    }

    private StudentRequest request(String enrollmentNumber, Long userId) {
        StudentRequest request = new StudentRequest();
        request.setEnrollmentNumber(enrollmentNumber);
        request.setSemester(4);
        request.setAcademicYear("2025-2026");
        request.setPhoneNumber("+1 555 0100");
        request.setUserId(userId);
        return request;
    }
}

package com.csitos.student.service;

import com.csitos.student.dto.StudentRequest;
import com.csitos.student.dto.StudentResponse;
import com.csitos.student.dto.CurrentStudentProfileResponse;
import com.csitos.student.entity.Student;
import com.csitos.student.repository.StudentRepository;
import com.csitos.studentSemester.entity.StudentSemester;
import com.csitos.studentSemester.entity.StudentSemesterStatus;
import com.csitos.studentSemester.repository.StudentSemesterRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class StudentService {

    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    @Autowired(required = false)
    private StudentSemesterRepository studentSemesterRepository;

    public StudentService(StudentRepository studentRepository, UserRepository userRepository) {
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public StudentResponse createStudent(StudentRequest request) {
        String enrollmentNumber = normalizeEnrollmentNumber(request.getEnrollmentNumber());
        if (studentRepository.existsByEnrollmentNumberIgnoreCase(enrollmentNumber)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A student with this enrollment number already exists");
        }

        User user = findStudentAccount(request.getUserId());
        if (studentRepository.findByUser_Id(user.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This user account is already linked to a student record");
        }

        Student student = new Student();
        updateStudentFields(student, request, enrollmentNumber, user);
        Student saved = studentRepository.save(student);
        ensureCurrentSemesterRecord(saved);
        return new StudentResponse(saved);
    }

    private void ensureCurrentSemesterRecord(Student student) {
        if (studentSemesterRepository == null || student.getId() == null
                || student.getSemester() == null || student.getAcademicYear() == null) {
            return;
        }
        if (studentSemesterRepository.existsByStudent_IdAndAcademicYearAndSemester(
                student.getId(), student.getAcademicYear(), student.getSemester())) {
            return;
        }
        if (studentSemesterRepository.findByStudent_IdAndStatus(
                student.getId(), StudentSemesterStatus.CURRENT).isPresent()) {
            return;
        }
        StudentSemester semesterRecord = new StudentSemester();
        semesterRecord.setStudent(student);
        semesterRecord.setAcademicYear(student.getAcademicYear());
        semesterRecord.setSemester(student.getSemester());
        semesterRecord.setEnrollmentDate(LocalDate.now());
        semesterRecord.setStatus(StudentSemesterStatus.CURRENT);
        studentSemesterRepository.save(semesterRecord);
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> getAllStudents() {
        return studentRepository.findAllByOrderByEnrollmentNumberAsc().stream()
                .map(StudentResponse::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentResponse getStudentById(Long id) {
        return new StudentResponse(findStudent(id));
    }

    @Transactional(readOnly = true)
    public CurrentStudentProfileResponse getMyProfile(String authenticatedEmail) {
        User user = userRepository.findByEmailIgnoreCase(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Authenticated user account was not found"));
        if (user.getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only student accounts can access the current student profile");
        }
        Student student = studentRepository.findByUser_Email(user.getEmail())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No student profile is linked to the authenticated account"));
        return new CurrentStudentProfileResponse(student);
    }

    @Transactional
    public StudentResponse updateStudent(Long id, StudentRequest request) {
        Student student = findStudent(id);
        String enrollmentNumber = normalizeEnrollmentNumber(request.getEnrollmentNumber());
        if (studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot(enrollmentNumber, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A student with this enrollment number already exists");
        }

        User user = findStudentAccount(request.getUserId());
        studentRepository.findByUser_Id(user.getId())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This user account is already linked to a student record");
                });

        if (request.getFullName() != null) {
            if (request.getFullName().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Full name cannot be blank");
            }
            user.setFullName(request.getFullName().trim());
        }
        if (request.getEmail() != null) {
            if (request.getEmail().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email cannot be blank");
            }
            String email = request.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
            userRepository.findByEmailIgnoreCase(email).filter(existing -> !existing.getId().equals(user.getId()))
                    .ifPresent(existing -> { throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "An account with this email already exists"); });
            user.setEmail(email);
        }

        updateStudentFields(student, request, enrollmentNumber, user);
        return new StudentResponse(studentRepository.save(student));
    }

    @Transactional
    public void deleteStudent(Long id) {
        Student student = findStudent(id);
        studentRepository.delete(student);
    }

    private Student findStudent(Long id) {
        return studentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Student not found"));
    }

    private User findStudentAccount(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "The associated user account does not exist"));
        if (user.getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The associated user account must have the STUDENT role");
        }
        return user;
    }

    private void updateStudentFields(
            Student student,
            StudentRequest request,
            String enrollmentNumber,
            User user
    ) {
        student.setEnrollmentNumber(enrollmentNumber);
        student.setSemester(request.getSemester());
        student.setAcademicYear(request.getAcademicYear().trim());
        student.setPhoneNumber(request.getPhoneNumber() == null || request.getPhoneNumber().isBlank()
                ? null
                : request.getPhoneNumber().trim());
        student.setUser(user);
    }

    private String normalizeEnrollmentNumber(String enrollmentNumber) {
        return enrollmentNumber.trim().toUpperCase();
    }
}

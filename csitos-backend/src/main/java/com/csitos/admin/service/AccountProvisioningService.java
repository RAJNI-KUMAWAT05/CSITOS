package com.csitos.admin.service;

import com.csitos.admin.dto.FacultyAccountProvisionRequest;
import com.csitos.admin.dto.ProvisionableAccountResponse;
import com.csitos.admin.dto.StudentAccountProvisionRequest;
import com.csitos.faculty.dto.FacultyRequest;
import com.csitos.faculty.dto.FacultyResponse;
import com.csitos.faculty.service.FacultyService;
import com.csitos.student.dto.StudentRequest;
import com.csitos.student.dto.StudentResponse;
import com.csitos.student.repository.StudentRepository;
import com.csitos.student.service.StudentService;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountProvisioningService {
    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final FacultyRepository facultyRepository;
    private final StudentService studentService;
    private final FacultyService facultyService;
    private final PasswordEncoder passwordEncoder;

    public AccountProvisioningService(
            UserRepository userRepository,
            StudentRepository studentRepository,
            FacultyRepository facultyRepository,
            StudentService studentService,
            FacultyService facultyService,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.facultyRepository = facultyRepository;
        this.studentService = studentService;
        this.facultyService = facultyService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<ProvisionableAccountResponse> availableStudentAccounts() {
        return userRepository.findByRoleOrderByFullNameAsc(Role.STUDENT).stream()
                .filter(User::isEnabled)
                .filter(user -> !studentRepository.existsByUser_Id(user.getId()))
                .map(ProvisionableAccountResponse::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProvisionableAccountResponse> availableFacultyAccounts() {
        return userRepository.findByRoleOrderByFullNameAsc(Role.FACULTY).stream()
                .filter(User::isEnabled)
                .filter(user -> !facultyRepository.existsByUser_Id(user.getId()))
                .map(ProvisionableAccountResponse::new)
                .toList();
    }

    @Transactional
    public StudentResponse createStudentAccount(StudentAccountProvisionRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email);
        User user = persistNewUser(request.fullName(), email, request.password(), Role.STUDENT);

        StudentRequest profile = new StudentRequest();
        profile.setEnrollmentNumber(request.enrollmentNumber());
        profile.setSemester(request.semester());
        profile.setAcademicYear(request.academicYear());
        profile.setPhoneNumber(request.phoneNumber());
        profile.setUserId(user.getId());
        return studentService.createStudent(profile);
    }

    @Transactional
    public void setStudentTemporaryPassword(Long studentId, String temporaryPassword) {
        if (temporaryPassword == null || temporaryPassword.isBlank()
                || temporaryPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Temporary password must be 8 to 72 characters and at most 72 UTF-8 bytes");
        }
        var student = studentRepository.findById(studentId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        User account = student.getUser();
        if (account == null || account.getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Student does not have a valid student account");
        }
        account.setPassword(passwordEncoder.encode(temporaryPassword));
        userRepository.save(account);
    }

    @Transactional
    public FacultyResponse provisionFacultyAccount(FacultyAccountProvisionRequest request) {
        User account;
        if (request.userId() != null) {
            if (hasNewAccountCredentials(request)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Provide either an existing faculty user ID or new account credentials");
            }
            account = userRepository.findById(request.userId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
            if (account.getRole() != Role.FACULTY) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "The associated user account must have the FACULTY role");
            }
        } else {
            if (request.fullName() == null || request.fullName().isBlank()
                    || request.email() == null || request.email().isBlank()
                    || request.password() == null || request.password().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Full name, email and password are required to create a faculty account");
            }
            String email = normalizeEmail(request.email());
            ensureEmailAvailable(email);
            account = persistNewUser(request.fullName(), email, request.password(), Role.FACULTY);
        }

        FacultyRequest profile = new FacultyRequest();
        profile.setUserId(account.getId());
        profile.setEmployeeId(request.employeeId());
        profile.setDesignation(request.designation());
        profile.setSpecialization(request.specialization());
        profile.setPhoneNumber(request.phoneNumber());
        profile.setJoiningDate(request.joiningDate());
        return facultyService.createFaculty(profile);
    }

    private User persistNewUser(String fullName, String email, String password, Role role) {
        User user = new User(fullName.trim(), email, passwordEncoder.encode(password), role);
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An account with this email already exists");
        }
    }

    private void ensureEmailAvailable(String email) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An account with this email already exists");
        }
    }

    private boolean hasNewAccountCredentials(FacultyAccountProvisionRequest request) {
        return request.fullName() != null || request.email() != null || request.password() != null;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}

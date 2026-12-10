package com.csitos.faculty.service;

import com.csitos.faculty.dto.FacultyRequest;
import com.csitos.faculty.dto.FacultyResponse;
import com.csitos.faculty.dto.FacultyUpdateRequest;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class FacultyService {
    private static final String EMPLOYEE_ID_CONSTRAINT = "uk_faculty_employee_id";
    private static final String FACULTY_USER_CONSTRAINT = "uk_faculty_user_id";

    private final FacultyRepository facultyRepository;
    private final UserRepository userRepository;

    public FacultyService(FacultyRepository facultyRepository, UserRepository userRepository) {
        this.facultyRepository = facultyRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public FacultyResponse createFaculty(FacultyRequest request) {
        validateRequired(request);
        String employeeId = normalizeEmployeeId(request.getEmployeeId());
        if (facultyRepository.existsByEmployeeIdIgnoreCase(employeeId)) {
            throw conflict("Employee ID already exists");
        }

        User user = findFacultyUser(request.getUserId());
        if (facultyRepository.existsByUser_Id(user.getId())) {
            throw conflict("This user is already linked to a faculty profile");
        }

        Faculty faculty = new Faculty();
        apply(faculty, request, employeeId);
        faculty.setJoiningDate(request.getJoiningDate());
        faculty.setUser(user);
        return save(faculty);
    }

    @Transactional(readOnly = true)
    public List<FacultyResponse> getAllFaculty() {
        return facultyRepository.findAllByOrderByEmployeeIdAsc().stream()
                .map(FacultyResponse::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public FacultyResponse getFacultyById(Long id) {
        return new FacultyResponse(findFaculty(id));
    }

    @Transactional(readOnly = true)
    public FacultyResponse getFacultyById(Long id, String requesterEmail, boolean admin) {
        Faculty faculty = findFaculty(id);
        if (!admin && (requesterEmail == null || requesterEmail.isBlank()
                || !faculty.getUser().getEmail().equalsIgnoreCase(requesterEmail))) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only access your own faculty profile");
        }
        return new FacultyResponse(faculty);
    }

    @Transactional(readOnly = true)
    public FacultyResponse getMyProfile(String authenticatedEmail) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authenticated user identity is unavailable");
        }
        return facultyRepository.findByUser_EmailIgnoreCase(authenticatedEmail)
                .map(FacultyResponse::new)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.NOT_FOUND, "No faculty profile is linked to this account"));
    }

    @Transactional
    public FacultyResponse updateFaculty(Long id, FacultyUpdateRequest request) {
        validateRequired(request);
        Faculty faculty = findFaculty(id);
        String employeeId = normalizeEmployeeId(request.getEmployeeId());
        if (facultyRepository.existsByEmployeeIdIgnoreCaseAndIdNot(employeeId, id)) {
            throw conflict("Employee ID already exists");
        }

        apply(faculty, request, employeeId);
        return save(faculty);
    }

    @Transactional
    public void deleteFaculty(Long id) {
        facultyRepository.delete(findFaculty(id));
    }

    private FacultyResponse save(Faculty faculty) {
        try {
            return new FacultyResponse(facultyRepository.saveAndFlush(faculty));
        } catch (DataIntegrityViolationException exception) {
            String constraint = violatedConstraint(exception);
            if (EMPLOYEE_ID_CONSTRAINT.equalsIgnoreCase(constraint)) {
                throw conflict("Employee ID already exists");
            }
            if (FACULTY_USER_CONSTRAINT.equalsIgnoreCase(constraint)) {
                throw conflict("This user is already linked to a faculty profile");
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Faculty profile could not be saved");
        }
    }

    private String violatedConstraint(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())) {
                return violation.getConstraintName();
            }
        }
        return null;
    }

    private Faculty findFaculty(Long id) {
        return facultyRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty profile not found"));
    }

    private User findFacultyUser(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getRole() != Role.FACULTY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The associated user account must have the FACULTY role");
        }
        return user;
    }

    private void validateRequired(FacultyRequest request) {
        if (request == null || request.getEmployeeId() == null || request.getEmployeeId().isBlank()
                || request.getDesignation() == null || request.getDesignation().isBlank()
                || request.getUserId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Employee ID, designation and user ID are required");
        }
    }

    private void validateRequired(FacultyUpdateRequest request) {
        if (request == null || request.getEmployeeId() == null || request.getEmployeeId().isBlank()
                || request.getDesignation() == null || request.getDesignation().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Employee ID and designation are required");
        }
    }

    private void apply(Faculty faculty, FacultyRequest request, String employeeId) {
        faculty.setEmployeeId(employeeId);
        faculty.setDesignation(request.getDesignation().trim());
        faculty.setSpecialization(trimToNull(request.getSpecialization()));
        faculty.setPhoneNumber(trimToNull(request.getPhoneNumber()));
    }

    private void apply(Faculty faculty, FacultyUpdateRequest request, String employeeId) {
        faculty.setEmployeeId(employeeId);
        faculty.setDesignation(request.getDesignation().trim());
        faculty.setSpecialization(trimToNull(request.getSpecialization()));
        faculty.setPhoneNumber(trimToNull(request.getPhoneNumber()));
        faculty.setJoiningDate(request.getJoiningDate());
    }

    private String normalizeEmployeeId(String employeeId) {
        return employeeId.trim().toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}

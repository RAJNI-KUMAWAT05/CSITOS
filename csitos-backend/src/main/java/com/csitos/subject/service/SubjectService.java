package com.csitos.subject.service;

import com.csitos.subject.dto.SubjectRequest;
import com.csitos.subject.dto.SubjectResponse;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.repository.SubjectRepository;
import java.util.List;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SubjectService {
    private static final String SUBJECT_CODE_CONSTRAINT = "uk_subjects_subject_code";
    private final SubjectRepository subjectRepository;

    public SubjectService(SubjectRepository subjectRepository) {
        this.subjectRepository = subjectRepository;
    }

    @Transactional
    public SubjectResponse createSubject(SubjectRequest request) {
        validate(request);
        String code = normalizeCode(request.getSubjectCode());
        if (subjectRepository.existsBySubjectCode(code)) {
            throw conflict();
        }
        Subject subject = new Subject();
        apply(subject, request, code);
        return save(subject);
    }

    @Transactional(readOnly = true)
    public List<SubjectResponse> getAllSubjects() {
        return subjectRepository.findAll().stream().map(SubjectResponse::new).toList();
    }

    @Transactional(readOnly = true)
    public SubjectResponse getSubjectById(Long id) {
        return new SubjectResponse(findSubject(id));
    }

    @Transactional
    public SubjectResponse updateSubject(Long id, SubjectRequest request) {
        validate(request);
        Subject subject = findSubject(id);
        String code = normalizeCode(request.getSubjectCode());
        if (subjectRepository.existsBySubjectCodeAndIdNot(code, id)) {
            throw conflict();
        }
        apply(subject, request, code);
        return save(subject);
    }

    @Transactional
    public SubjectResponse updateSubjectStatus(Long id, boolean active) {
        Subject subject = findSubject(id);
        subject.setActive(active);
        return new SubjectResponse(subjectRepository.saveAndFlush(subject));
    }

    @Transactional
    public void deleteSubject(Long id) {
        subjectRepository.delete(findSubject(id));
    }

    @Transactional(readOnly = true)
    public List<SubjectResponse> getSubjectsBySemester(Integer semester) {
        validateSemester(semester);
        return subjectRepository.findBySemesterOrderBySubjectCodeAsc(semester).stream()
                .map(SubjectResponse::new).toList();
    }

    @Transactional(readOnly = true)
    public List<SubjectResponse> getActiveSubjectsBySemester(Integer semester) {
        validateSemester(semester);
        return subjectRepository.findBySemesterAndActiveTrueOrderBySubjectCodeAsc(semester).stream()
                .map(SubjectResponse::new).toList();
    }

    private SubjectResponse save(Subject subject) {
        try {
            return new SubjectResponse(subjectRepository.saveAndFlush(subject));
        } catch (DataIntegrityViolationException exception) {
            String constraint = violatedConstraint(exception);
            if (SUBJECT_CODE_CONSTRAINT.equalsIgnoreCase(constraint)) {
                throw conflict();
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Subject could not be saved");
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

    private Subject findSubject(Long id) {
        return subjectRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
    }

    private void validate(SubjectRequest request) {
        if (request == null || request.getSubjectCode() == null || request.getSubjectCode().isBlank()
                || request.getSubjectCode().trim().length() > 30
                || request.getSubjectName() == null || request.getSubjectName().isBlank()
                || request.getSubjectName().trim().length() > 150
                || request.getSubjectType() == null || request.getCredits() == null
                || request.getCredits().signum() <= 0
                || request.getCredits().precision() - request.getCredits().scale() > 3
                || request.getCredits().scale() > 2
                || request.getDescription() != null && request.getDescription().length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid subject data");
        }
        validateSemester(request.getSemester());
    }

    private void validateSemester(Integer semester) {
        if (semester == null || semester < 1 || semester > 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Semester must be between 1 and 8");
        }
    }

    private void apply(Subject subject, SubjectRequest request, String code) {
        subject.setSubjectCode(code);
        subject.setSubjectName(request.getSubjectName().trim());
        subject.setSubjectType(request.getSubjectType());
        subject.setSemester(request.getSemester());
        subject.setCredits(request.getCredits());
        subject.setDescription(request.getDescription() == null || request.getDescription().isBlank()
                ? null : request.getDescription().trim());
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Subject code already exists");
    }
}

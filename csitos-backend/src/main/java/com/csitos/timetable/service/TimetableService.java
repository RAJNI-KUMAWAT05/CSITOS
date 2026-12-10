package com.csitos.timetable.service;

import com.csitos.classroom.entity.ClassSection;
import com.csitos.classroom.repository.ClassSectionRepository;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import com.csitos.faculty.entity.Faculty;
import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.notification.service.NotificationService;
import com.csitos.student.repository.StudentRepository;
import com.csitos.subject.entity.Subject;
import com.csitos.subject.entity.SubjectType;
import com.csitos.subject.repository.SubjectRepository;
import com.csitos.timetable.dto.TimetableEntryRequest;
import com.csitos.timetable.dto.TimetableEntryResponse;
import com.csitos.timetable.dto.TimetableValidationDtos.ValidationBatchRequest;
import com.csitos.timetable.dto.TimetableValidationDtos.ValidationIssue;
import com.csitos.timetable.dto.TimetableValidationDtos.ValidationReport;
import com.csitos.timetable.dto.TimetableValidationDtos.ValidationRowInput;
import com.csitos.timetable.entity.Lab;
import com.csitos.timetable.entity.LabAllocation;
import com.csitos.timetable.entity.TimetableEntry;
import com.csitos.timetable.repository.LabRepository;
import com.csitos.timetable.repository.TimetableEntryRepository;
import com.csitos.timetable.repository.TimetableUploadRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TimetableService {

    private final TimetableEntryRepository timetableRepository;
    private final TimetableUploadRepository timetableUploadRepository;
    private final ClassSectionRepository classSectionRepository;
    private final FacultyRepository facultyRepository;
    private final SubjectRepository subjectRepository;
    private final StudentRepository studentRepository;
    private final StudentClassAssignmentRepository studentClassAssignmentRepository;
    private final LabRepository labRepository;
    private final NotificationService notificationService;
    private final ZoneId zone;

    public TimetableService(
            TimetableEntryRepository timetableRepository,
            TimetableUploadRepository timetableUploadRepository,
            ClassSectionRepository classSectionRepository,
            FacultyRepository facultyRepository,
            SubjectRepository subjectRepository,
            StudentRepository studentRepository,
            StudentClassAssignmentRepository studentClassAssignmentRepository,
            LabRepository labRepository,
            NotificationService notificationService,
            @Value("${app.time-zone:Asia/Kolkata}") String timeZone
    ) {
        this.timetableRepository = timetableRepository;
        this.timetableUploadRepository = timetableUploadRepository;
        this.classSectionRepository = classSectionRepository;
        this.facultyRepository = facultyRepository;
        this.subjectRepository = subjectRepository;
        this.studentRepository = studentRepository;
        this.studentClassAssignmentRepository = studentClassAssignmentRepository;
        this.labRepository = labRepository;
        this.notificationService = notificationService;
        this.zone = ZoneId.of(timeZone);
    }

    private record ParsedSlot(
            int rowIndex,
            String academicYear,
            Integer semester,
            DayOfWeek dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            String className,
            Long facultyId,
            String batchName
    ) {}

    @Transactional(readOnly = true)
    public List<TimetableEntryResponse> list(
            String academicYear,
            Integer semester,
            Long classSectionId,
            Long facultyId,
            DayOfWeek dayOfWeek,
            boolean labOnly
    ) {
        return list(academicYear, semester, classSectionId, facultyId, dayOfWeek, labOnly, false);
    }

    @Transactional(readOnly = true)
    public List<TimetableEntryResponse> listWithDrafts(
            String academicYear,
            Integer semester,
            Long classSectionId,
            Long facultyId,
            DayOfWeek dayOfWeek,
            boolean labOnly
    ) {
        return list(academicYear, semester, classSectionId, facultyId, dayOfWeek, labOnly, true);
    }

    private List<TimetableEntryResponse> list(
            String academicYear,
            Integer semester,
            Long classSectionId,
            Long facultyId,
            DayOfWeek dayOfWeek,
            boolean labOnly,
            boolean includeUnpublished
    ) {
        return timetableRepository.findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc().stream()
                .filter(e -> academicYear == null || academicYear.isBlank() || e.getAcademicYear().equalsIgnoreCase(academicYear.trim()))
                .filter(e -> includeUnpublished || e.isPublished())
                .filter(e -> semester == null || e.getSemester().equals(semester))
                .filter(e -> classSectionId == null || e.getClassSection().getId().equals(classSectionId))
                .filter(e -> facultyId == null || e.getFaculty().getId().equals(facultyId))
                .filter(e -> dayOfWeek == null || e.getDayOfWeek() == dayOfWeek)
                .filter(e -> !labOnly || e.getLabAllocation() != null)
                .map(TimetableEntryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public TimetableEntryResponse getById(Long id) {
        TimetableEntry entry = timetableRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Timetable entry not found"));
        return TimetableEntryResponse.from(entry);
    }

    @Transactional(readOnly = true)
    public List<TimetableEntryResponse> myFacultyTimetable(String email, String academicYear, boolean labOnly) {
        return timetableRepository
                .findByFaculty_User_EmailIgnoreCaseOrderByAcademicYearDescDayOfWeekAscStartTimeAsc(email)
                .stream()
                .filter(e -> academicYear == null || academicYear.isBlank() || e.getAcademicYear().equalsIgnoreCase(academicYear.trim()))
                .filter(TimetableEntry::isPublished)
                .filter(e -> !labOnly || e.getLabAllocation() != null)
                .map(TimetableEntryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TimetableEntryResponse> myStudentTimetable(String email, String academicYear) {
        var studentOpt = studentRepository.findByUser_Email(email);
        if (studentOpt.isEmpty()) {
            return List.of();
        }
        var student = studentOpt.get();
        String year = (academicYear != null && !academicYear.isBlank()) ? academicYear.trim() : student.getAcademicYear();
        var assignmentOpt = studentClassAssignmentRepository.findByStudent_IdAndAcademicYearAndActiveTrue(student.getId(), year);
        if (assignmentOpt.isEmpty()) {
            return List.of();
        }
        Long classId = assignmentOpt.get().getClassSection().getId();
        Integer studentSemester = student.getSemester();
        return timetableRepository.findByClassSection_IdOrderByAcademicYearDescDayOfWeekAscStartTimeAsc(classId).stream()
                .filter(e -> e.getAcademicYear().equalsIgnoreCase(year))
                .filter(TimetableEntry::isPublished)
                .filter(e -> studentSemester == null || e.getSemester().equals(studentSemester))
                .map(TimetableEntryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ValidationReport validateBatch(ValidationBatchRequest batch) {
        List<ValidationRowInput> rows = batch != null && batch.entries() != null ? batch.entries() : List.of();
        List<ValidationIssue> errors = new ArrayList<>();
        List<ValidationIssue> warnings = new ArrayList<>();

        if (rows.isEmpty()) {
            errors.add(new ValidationIssue(-1, "entries", "ERROR", "Add at least one timetable row before validating."));
            return new ValidationReport(false, 0, errors.size(), 0, errors, warnings);
        }

        Set<Long> ignoredDraftIds = new HashSet<>();
        if (batch != null && batch.uploadId() != null) {
            timetableRepository.findByUploadIdOrderByDayOfWeekAscStartTimeAsc(batch.uploadId()).stream()
                    .filter(e -> !e.isPublished())
                    .map(TimetableEntry::getId)
                    .forEach(ignoredDraftIds::add);
        }

        List<TimetableEntry> existingEntries = timetableRepository.findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc().stream()
                .filter(e -> !ignoredDraftIds.contains(e.getId()))
                .toList();

        Map<Long, Faculty> facultyCache = new HashMap<>();
        facultyRepository.findAll().forEach(f -> facultyCache.put(f.getId(), f));

        List<ParsedSlot> validSlots = new ArrayList<>();

        for (int i = 0; i < rows.size(); i++) {
            ValidationRowInput row = rows.get(i);
            boolean rowOk = true;
            String year = trimToEmpty(row.academicYear());
            if (!year.matches("\\d{4}-\\d{4}")) {
                errors.add(new ValidationIssue(i, "academicYear", "ERROR", "Academic year must use YYYY-YYYY format."));
                rowOk = false;
            }
            Integer sem = row.semester();
            if (sem == null || sem < 1 || sem > 8) {
                errors.add(new ValidationIssue(i, "semester", "ERROR", "Semester must be between 1 and 8."));
                rowOk = false;
            }

            DayOfWeek day = parseDayOfWeek(row.dayOfWeek());
            if (day == null) {
                errors.add(new ValidationIssue(i, "day", "ERROR", "Day of week is missing or invalid."));
                rowOk = false;
            }

            LocalTime start = parseLocalTime(row.startTime());
            LocalTime end = parseLocalTime(row.endTime());
            if (start == null) {
                errors.add(new ValidationIssue(i, "startTime", "ERROR", "Valid start time is required."));
                rowOk = false;
            }
            if (end == null) {
                errors.add(new ValidationIssue(i, "endTime", "ERROR", "Valid end time is required."));
                rowOk = false;
            }
            if (start != null && end != null && !end.isAfter(start)) {
                errors.add(new ValidationIssue(i, "endTime", "ERROR", "End time must be after start time."));
                rowOk = false;
            }

            String className = trimToEmpty(row.className());
            if (className.isEmpty()) {
                errors.add(new ValidationIssue(i, "className", "ERROR", "Class section is required."));
                rowOk = false;
            }
            String subjectName = trimToEmpty(row.subjectName());
            if (subjectName.isEmpty()) {
                errors.add(new ValidationIssue(i, "subject", "ERROR", "Subject name is required."));
                rowOk = false;
            }
            String room = trimToEmpty(row.room());
            if (room.isEmpty()) {
                errors.add(new ValidationIssue(i, "room", "ERROR", "Room or lab is required."));
                rowOk = false;
            }

            Faculty fac = row.facultyId() != null ? facultyCache.get(row.facultyId()) : null;
            if (fac == null) {
                errors.add(new ValidationIssue(i, "facultyId", "ERROR", "Assigned faculty member is required."));
                rowOk = false;
            }

            boolean isLab = Boolean.TRUE.equals(row.labAllocated())
                    || "LAB".equalsIgnoreCase(trimToEmpty(row.sessionType()))
                    || "PRACTICAL".equalsIgnoreCase(trimToEmpty(row.sessionType()));
            String batchName = trimToEmpty(row.batchName());
            if (isLab && batchName.isEmpty()) {
                warnings.add(new ValidationIssue(i, "batchName", "WARNING", "Lab batch name is blank; 'Full class' will be used."));
                batchName = "Full class";
            }

            if (!rowOk) {
                continue;
            }

            // Class semester consistency & configured lab validation
            if (!className.isEmpty() && !year.isEmpty()) {
                var sectionOpt = classSectionRepository.findByClassNameIgnoreCaseAndAcademicYear(className, year);
                if (sectionOpt.isPresent()) {
                    ClassSection sec = sectionOpt.get();
                    if (!sec.isActive()) {
                        errors.add(new ValidationIssue(i, "className", "ERROR", "Class section " + sec.getClassName() + " is inactive."));
                    } else if (!sec.getSemester().equals(sem)) {
                        errors.add(new ValidationIssue(i, "semester", "ERROR",
                                "Class " + sec.getClassName() + " (" + year + ") belongs to Semester " + sec.getSemester() + "."));
                    }
                    checkLabMatchForValidation(i, room, sec.getId(), year, errors);
                }
            }

            ParsedSlot slot = new ParsedSlot(i, year, sem, day, start, end, room, className, fac.getId(), batchName.isEmpty() ? null : batchName);

            // Check against existing DB entries
            for (TimetableEntry existing : existingEntries) {
                if (!existing.getAcademicYear().equalsIgnoreCase(year)
                        || existing.getDayOfWeek() != day
                        || !timesOverlap(existing.getStartTime(), existing.getEndTime(), start, end)) {
                    continue;
                }
                if (existing.getFaculty().getId().equals(fac.getId())) {
                    errors.add(new ValidationIssue(i, "facultyId", "ERROR",
                            "Faculty conflict: " + fac.getUser().getFullName() + " already teaches "
                                    + existing.getSubject().getSubjectName() + " in " + existing.getRoom()
                                    + " (" + existing.getStartTime() + "-" + existing.getEndTime() + ")."));
                }
                if (existing.getRoom().equalsIgnoreCase(room)) {
                    errors.add(new ValidationIssue(i, "room", "ERROR",
                            "Room/Lab conflict: " + room + " is already booked for "
                                    + existing.getClassSection().getClassName()
                                    + " (" + existing.getStartTime() + "-" + existing.getEndTime() + ")."));
                }
                if (existing.getClassSection().getClassName().equalsIgnoreCase(className)
                        && batchesOverlap(existing.getBatchName(), slot.batchName())) {
                    errors.add(new ValidationIssue(i, "startTime", "ERROR",
                            "Overlapping class slot for " + className + " (" + existing.getSubject().getSubjectCode()
                                    + " " + existing.getStartTime() + "-" + existing.getEndTime() + ")."));
                }
            }

            // Check against earlier rows in this same batch
            for (ParsedSlot prev : validSlots) {
                if (!prev.academicYear().equalsIgnoreCase(year)
                        || prev.dayOfWeek() != day
                        || !timesOverlap(prev.startTime(), prev.endTime(), start, end)) {
                    continue;
                }
                int prevRowNum = prev.rowIndex() + 1;
                if (prev.facultyId().equals(fac.getId())) {
                    errors.add(new ValidationIssue(i, "facultyId", "ERROR",
                            "Batch faculty conflict with row " + prevRowNum + " (" + start + "-" + end + ")."));
                }
                if (prev.room().equalsIgnoreCase(room)) {
                    errors.add(new ValidationIssue(i, "room", "ERROR",
                            "Batch room conflict with row " + prevRowNum + " in " + room + " (" + start + "-" + end + ")."));
                }
                if (prev.className().equalsIgnoreCase(className) && batchesOverlap(prev.batchName(), slot.batchName())) {
                    errors.add(new ValidationIssue(i, "startTime", "ERROR",
                            "Overlapping time slot with row " + prevRowNum + " for " + className + "."));
                }
            }

            validSlots.add(slot);
        }

        return new ValidationReport(errors.isEmpty(), rows.size(), errors.size(), warnings.size(), errors, warnings);
    }

    @Transactional
    public TimetableEntryResponse create(TimetableEntryRequest request) {
        return create(request, null);
    }

    @Transactional
    public TimetableEntryResponse create(TimetableEntryRequest request, String actorEmail) {
        TimetableEntry entry = new TimetableEntry();
        applyAndValidate(entry, request, null);
        LocalDateTime now = LocalDateTime.now(zone);
        entry.setPublished(true);
        entry.setPublishedBy(actorEmail);
        entry.setPublishedAt(now);
        TimetableEntry saved = timetableRepository.save(entry);
        TimetableEntry loaded = timetableRepository.findWithDetailsById(saved.getId()).orElse(saved);
        notifyEntryPublished(loaded);
        return TimetableEntryResponse.from(loaded);
    }

    @Transactional
    public TimetableEntryResponse createDraft(TimetableEntryRequest request) {
        TimetableEntry entry = new TimetableEntry();
        applyAndValidate(entry, request, null);
        entry.setPublished(false);
        TimetableEntry saved = timetableRepository.save(entry);
        return TimetableEntryResponse.from(timetableRepository.findWithDetailsById(saved.getId()).orElse(saved));
    }

    @Transactional
    public List<TimetableEntryResponse> createDrafts(List<TimetableEntryRequest> requests) {
        return requests.stream().map(this::createDraft).toList();
    }

    @Transactional
    public List<TimetableEntryResponse> saveUploadDrafts(Long uploadId, List<TimetableEntryRequest> requests) {
        validateBatchOrThrow(uploadId, requests);
        replaceUnpublishedUploadDrafts(uploadId);

        List<TimetableEntryResponse> created = new ArrayList<>();
        for (TimetableEntryRequest request : requests) {
            TimetableEntry entry = new TimetableEntry();
            applyAndValidate(entry, request, null);
            entry.setUploadId(uploadId);
            entry.setPublished(false);
            TimetableEntry saved = timetableRepository.save(entry);
            created.add(TimetableEntryResponse.from(timetableRepository.findWithDetailsById(saved.getId()).orElse(saved)));
        }
        return created;
    }

    @Transactional
    public List<TimetableEntryResponse> publishUpload(Long uploadId, List<TimetableEntryRequest> requests, String actorEmail) {
        List<TimetableEntry> existingForUpload = timetableRepository.findByUploadIdOrderByDayOfWeekAscStartTimeAsc(uploadId);
        List<TimetableEntry> alreadyPublished = existingForUpload.stream().filter(TimetableEntry::isPublished).toList();
        if (!alreadyPublished.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This timetable upload is already published. Unpublish it first or edit entries individually to make changes."
            );
        }

        validateBatchOrThrow(uploadId, requests);
        replaceUnpublishedUploadDrafts(uploadId);

        LocalDateTime publishedAt = LocalDateTime.now(zone);
        List<TimetableEntry> savedEntries = new ArrayList<>();
        for (TimetableEntryRequest request : requests) {
            TimetableEntry entry = new TimetableEntry();
            applyAndValidate(entry, request, null);
            entry.setUploadId(uploadId);
            entry.setPublished(true);
            entry.setPublishedBy(actorEmail);
            entry.setPublishedAt(publishedAt);
            TimetableEntry saved = timetableRepository.save(entry);
            TimetableEntry loaded = timetableRepository.findWithDetailsById(saved.getId()).orElse(saved);
            savedEntries.add(loaded);
            notifyEntryPublished(loaded);
        }

        return savedEntries.stream().map(TimetableEntryResponse::from).toList();
    }

    @Transactional
    public List<TimetableEntryResponse> unpublishUpload(Long uploadId, String actorEmail) {
        List<TimetableEntry> entries = timetableRepository.findByUploadIdOrderByDayOfWeekAscStartTimeAsc(uploadId);
        List<TimetableEntry> unpublished = new ArrayList<>();
        for (TimetableEntry entry : entries) {
            if (entry.isPublished()) {
                entry.setPublished(false);
                timetableRepository.save(entry);
                notifyEntryUnpublished(entry, actorEmail);
            }
            unpublished.add(entry);
        }
        return unpublished.stream()
                .map(e -> TimetableEntryResponse.from(timetableRepository.findWithDetailsById(e.getId()).orElse(e)))
                .toList();
    }

    @Transactional
    public TimetableEntryResponse setPublished(Long id, boolean published) {
        return setPublished(id, published, null);
    }

    @Transactional
    public TimetableEntryResponse setPublished(Long id, boolean published, String actorEmail) {
        TimetableEntry entry = timetableRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Timetable entry not found"));

        boolean wasPublished = entry.isPublished();
        if (published == wasPublished) {
            return TimetableEntryResponse.from(entry);
        }

        if (published) {
            var request = toRequest(entry);
            checkConflicts(entry.getAcademicYear(), request, entry.getClassSection().getId(), entry.getRoom(), entry.getBatchName(), id);
            validateConfiguredLabIfMatched(entry.getRoom(), entry.getClassSection().getId(), entry.getAcademicYear());
            entry.setPublished(true);
            entry.setPublishedBy(actorEmail);
            entry.setPublishedAt(LocalDateTime.now(zone));
            timetableRepository.save(entry);
            TimetableEntry loaded = timetableRepository.findWithDetailsById(id).orElse(entry);
            notifyEntryPublished(loaded);
            return TimetableEntryResponse.from(loaded);
        } else {
            entry.setPublished(false);
            timetableRepository.save(entry);
            notifyEntryUnpublished(entry, actorEmail);
            return TimetableEntryResponse.from(timetableRepository.findWithDetailsById(id).orElse(entry));
        }
    }

    @Transactional
    public List<TimetableEntryResponse> publishAllDrafts() {
        return publishAllDrafts(null);
    }

    @Transactional
    public List<TimetableEntryResponse> publishAllDrafts(String actorEmail) {
        List<TimetableEntry> drafts = timetableRepository.findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc().stream()
                .filter(e -> !e.isPublished())
                .toList();
        LocalDateTime now = LocalDateTime.now(zone);
        Set<Long> affectedUploadIds = new HashSet<>();

        for (TimetableEntry entry : drafts) {
            var request = toRequest(entry);
            checkConflicts(entry.getAcademicYear(), request, entry.getClassSection().getId(), entry.getRoom(), entry.getBatchName(), entry.getId());
            validateConfiguredLabIfMatched(entry.getRoom(), entry.getClassSection().getId(), entry.getAcademicYear());
            entry.setPublished(true);
            entry.setPublishedBy(actorEmail);
            entry.setPublishedAt(now);
            timetableRepository.save(entry);
            if (entry.getUploadId() != null) {
                affectedUploadIds.add(entry.getUploadId());
            }
        }

        for (Long uploadId : affectedUploadIds) {
            timetableUploadRepository.findById(uploadId).ifPresent(upload -> {
                boolean allPublished = timetableRepository.findByUploadIdOrderByDayOfWeekAscStartTimeAsc(uploadId).stream()
                        .allMatch(TimetableEntry::isPublished);
                if (allPublished) {
                    upload.setStatus("PUBLISHED");
                    upload.setPublishedBy(actorEmail);
                    upload.setPublishedAt(now);
                    timetableUploadRepository.save(upload);
                }
            });
        }

        List<TimetableEntryResponse> responses = new ArrayList<>();
        for (TimetableEntry draft : drafts) {
            TimetableEntry loaded = timetableRepository.findWithDetailsById(draft.getId()).orElse(draft);
            notifyEntryPublished(loaded);
            responses.add(TimetableEntryResponse.from(loaded));
        }
        return responses;
    }

    @Transactional
    public TimetableEntryResponse update(Long id, TimetableEntryRequest request) {
        return update(id, request, null);
    }

    @Transactional
    public TimetableEntryResponse update(Long id, TimetableEntryRequest request, String actorEmail) {
        TimetableEntry entry = timetableRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Timetable entry not found"));

        boolean wasPublished = entry.isPublished();
        Faculty previousFaculty = entry.getFaculty();
        String prevSubject = entry.getSubject().getSubjectName();
        DayOfWeek prevDay = entry.getDayOfWeek();
        LocalTime prevStart = entry.getStartTime();
        LocalTime prevEnd = entry.getEndTime();
        String prevRoom = entry.getRoom();

        applyAndValidate(entry, request, id);
        TimetableEntry saved = timetableRepository.save(entry);
        TimetableEntry loaded = timetableRepository.findWithDetailsById(saved.getId()).orElse(saved);

        if (wasPublished) {
            notifyEntryChangedIfNeeded(loaded, previousFaculty, prevSubject, prevDay, prevStart, prevEnd, prevRoom, actorEmail);
        }
        return TimetableEntryResponse.from(loaded);
    }

    @Transactional
    public void delete(Long id) {
        TimetableEntry entry = timetableRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Timetable entry not found"));
        boolean wasPublished = entry.isPublished();
        var facultyUser = entry.getFaculty().getUser();
        String details = formatSlotDetails(entry);
        timetableRepository.delete(entry);
        if (wasPublished && facultyUser != null) {
            String key = "tt-cancelled:" + id + ":" + System.nanoTime();
            notificationService.notifyOnce(
                    facultyUser,
                    "TIMETABLE_CANCELLED",
                    "Scheduled class removed from timetable",
                    details + " has been removed from the published timetable.",
                    key,
                    "TIMETABLE_ENTRY",
                    id
            );
        }
    }

    private void replaceUnpublishedUploadDrafts(Long uploadId) {
        if (uploadId == null) return;
        List<TimetableEntry> priorDrafts = timetableRepository.findByUploadIdOrderByDayOfWeekAscStartTimeAsc(uploadId).stream()
                .filter(e -> !e.isPublished())
                .toList();
        if (!priorDrafts.isEmpty()) {
            timetableRepository.deleteAll(priorDrafts);
            timetableRepository.flush();
        }
    }

    private void validateBatchOrThrow(Long uploadId, List<TimetableEntryRequest> requests) {
        List<ValidationRowInput> inputs = requests.stream()
                .map(r -> new ValidationRowInput(
                        r.academicYear(),
                        r.semester(),
                        r.dayOfWeek() != null ? r.dayOfWeek().name() : null,
                        r.startTime() != null ? r.startTime().toString() : null,
                        r.endTime() != null ? r.endTime().toString() : null,
                        r.room(),
                        r.className(),
                        r.facultyId(),
                        r.subjectName(),
                        r.subjectCode(),
                        r.labAllocated(),
                        r.batchName(),
                        r.sessionType()
                ))
                .toList();
        ValidationReport report = validateBatch(new ValidationBatchRequest(uploadId, inputs));
        if (!report.valid() && !report.errors().isEmpty()) {
            ValidationIssue first = report.errors().get(0);
            String rowPrefix = first.rowIndex() >= 0 ? "Row " + (first.rowIndex() + 1) + ": " : "";
            HttpStatus status = first.message().toLowerCase(Locale.ROOT).contains("conflict")
                    || first.message().toLowerCase(Locale.ROOT).contains("overlap")
                    || first.message().toLowerCase(Locale.ROOT).contains("capacity")
                    || first.message().toLowerCase(Locale.ROOT).contains("unavailable")
                    ? HttpStatus.CONFLICT
                    : HttpStatus.BAD_REQUEST;
            throw new ResponseStatusException(status, rowPrefix + first.message());
        }
    }

    private void notifyEntryPublished(TimetableEntry entry) {
        if (entry == null || !entry.isPublished() || entry.getFaculty() == null || entry.getFaculty().getUser() == null) {
            return;
        }
        String stamp = entry.getPublishedAt() != null
                ? entry.getPublishedAt().withNano(0).toString()
                : LocalDateTime.now(zone).withNano(0).toString();
        String eventKey = "tt-published:" + entry.getId() + ":" + stamp;
        notificationService.notifyOnce(
                entry.getFaculty().getUser(),
                "TIMETABLE_PUBLISHED",
                "Timetable published: class assigned",
                formatSlotDetails(entry),
                eventKey,
                "TIMETABLE_ENTRY",
                entry.getId()
        );
    }

    private void notifyEntryUnpublished(TimetableEntry entry, String actorEmail) {
        if (entry == null || entry.getFaculty() == null || entry.getFaculty().getUser() == null) {
            return;
        }
        String eventKey = "tt-unpublished:" + entry.getId() + ":" + System.nanoTime();
        String by = actorEmail != null && !actorEmail.isBlank() ? " by " + actorEmail : "";
        notificationService.notifyOnce(
                entry.getFaculty().getUser(),
                "TIMETABLE_UNPUBLISHED",
                "Timetable entry unpublished",
                formatSlotDetails(entry) + " was unpublished for revision" + by + ".",
                eventKey,
                "TIMETABLE_ENTRY",
                entry.getId()
        );
    }

    private void notifyEntryChangedIfNeeded(
            TimetableEntry updated,
            Faculty previousFaculty,
            String prevSubject,
            DayOfWeek prevDay,
            LocalTime prevStart,
            LocalTime prevEnd,
            String prevRoom,
            String actorEmail
    ) {
        boolean facultyChanged = !Objects.equals(previousFaculty.getId(), updated.getFaculty().getId());
        boolean scheduleChanged = !Objects.equals(prevSubject, updated.getSubject().getSubjectName())
                || prevDay != updated.getDayOfWeek()
                || !Objects.equals(prevStart, updated.getStartTime())
                || !Objects.equals(prevEnd, updated.getEndTime())
                || !prevRoom.equalsIgnoreCase(updated.getRoom());

        if (!facultyChanged && !scheduleChanged) {
            return;
        }

        String stamp = LocalDateTime.now(zone).toString();
        if (facultyChanged) {
            if (previousFaculty.getUser() != null) {
                notificationService.notifyOnce(
                        previousFaculty.getUser(),
                        "TIMETABLE_UPDATED",
                        "Class assignment removed",
                        prevSubject + " · " + updated.getClassSection().getClassName() + " · " + prevDay + " "
                                + prevStart + "–" + prevEnd + " was reassigned to "
                                + updated.getFaculty().getUser().getFullName() + ".",
                        "tt-reassigned-old:" + updated.getId() + ":" + stamp,
                        "TIMETABLE_ENTRY",
                        updated.getId()
                );
            }
            if (updated.getFaculty().getUser() != null) {
                notificationService.notifyOnce(
                        updated.getFaculty().getUser(),
                        "TIMETABLE_UPDATED",
                        "New class assigned in timetable",
                        formatSlotDetails(updated),
                        "tt-reassigned-new:" + updated.getId() + ":" + stamp,
                        "TIMETABLE_ENTRY",
                        updated.getId()
                );
            }
        } else if (updated.getFaculty().getUser() != null) {
            String msg = "Updated from (" + prevSubject + ", " + prevDay + " " + prevStart + "–" + prevEnd + ", " + prevRoom + ") to "
                    + formatSlotDetails(updated) + (actorEmail != null ? " by " + actorEmail : "") + ".";
            notificationService.notifyOnce(
                    updated.getFaculty().getUser(),
                    "TIMETABLE_UPDATED",
                    "Published timetable class updated",
                    msg,
                    "tt-updated:" + updated.getId() + ":" + stamp,
                    "TIMETABLE_ENTRY",
                    updated.getId()
            );
        }
    }

    private String formatSlotDetails(TimetableEntry entry) {
        return entry.getSubject().getSubjectName() + " (" + entry.getSubject().getSubjectCode() + ") · "
                + entry.getClassSection().getClassName() + " (Sem " + entry.getSemester() + ") · "
                + entry.getDayOfWeek() + " " + entry.getStartTime() + "–" + entry.getEndTime()
                + " · " + entry.getRoom();
    }

    private TimetableEntryRequest toRequest(TimetableEntry entry) {
        return new TimetableEntryRequest(
                entry.getAcademicYear(),
                entry.getSemester(),
                entry.getDayOfWeek(),
                entry.getStartTime(),
                entry.getEndTime(),
                entry.getRoom(),
                entry.getClassSection().getClassName(),
                entry.getFaculty().getId(),
                entry.getSubject().getSubjectName(),
                entry.getLabAllocation() != null,
                entry.getBatchName(),
                entry.getSubject().getSubjectCode(),
                entry.getSubject().getSubjectType().name()
        );
    }

    private void applyAndValidate(TimetableEntry entry, TimetableEntryRequest request, Long excludeId) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End time must be after start time");
        }

        String academicYear = request.academicYear().trim();
        String room = request.room().trim();
        String className = request.className().trim();
        String subjectName = request.subjectName().trim();
        String subjectCode = request.subjectCode() == null ? null : request.subjectCode().trim().toUpperCase(Locale.ROOT);
        if (subjectCode != null && subjectCode.isEmpty()) subjectCode = null;
        String batchName = request.batchName() == null ? null : request.batchName().trim();
        if (batchName != null && batchName.isEmpty()) batchName = null;

        Faculty faculty = facultyRepository.findById(request.facultyId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty profile not found"));

        boolean isLab = Boolean.TRUE.equals(request.labAllocated())
                || "LAB".equalsIgnoreCase(trimToEmpty(request.sessionType()))
                || "PRACTICAL".equalsIgnoreCase(trimToEmpty(request.sessionType()));
        if (isLab && batchName == null) {
            batchName = "Full class";
        }

        ClassSection classSection = resolveOrCreateClassSection(className, request.semester(), academicYear);
        Subject subject = resolveOrCreateSubject(subjectName, subjectCode, request.semester(), isLab);

        checkConflicts(academicYear, request, classSection.getId(), room, batchName, excludeId);
        validateConfiguredLabIfMatched(room, classSection.getId(), academicYear);

        entry.setAcademicYear(academicYear);
        entry.setSemester(request.semester());
        entry.setDayOfWeek(request.dayOfWeek());
        entry.setStartTime(request.startTime());
        entry.setEndTime(request.endTime());
        entry.setRoom(room);
        entry.setBatchName(batchName);
        entry.setClassSection(classSection);
        entry.setFaculty(faculty);
        entry.setSubject(subject);

        if (isLab) {
            LabAllocation lab = entry.getLabAllocation();
            if (lab == null) {
                lab = new LabAllocation();
                lab.setTimetableEntry(entry);
                entry.setLabAllocation(lab);
            }
            lab.setBatchName(batchName);
        } else {
            entry.setLabAllocation(null);
        }
    }

    private ClassSection resolveOrCreateClassSection(String className, Integer semester, String academicYear) {
        var existingOpt = classSectionRepository.findByClassNameIgnoreCaseAndAcademicYear(className, academicYear);
        if (existingOpt.isPresent()) {
            ClassSection existing = existingOpt.get();
            if (!existing.isActive()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Class section " + existing.getClassName() + " is inactive");
            }
            if (!existing.getSemester().equals(semester)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Class " + existing.getClassName() + " (" + academicYear + ") belongs to Semester " + existing.getSemester()
                );
            }
            return existing;
        }
        ClassSection created = new ClassSection();
        created.setClassName(className);
        created.setSemester(semester);
        created.setAcademicYear(academicYear);
        created.setActive(true);
        return classSectionRepository.save(created);
    }

    private Subject resolveOrCreateSubject(String subjectName, String requestedCode, Integer semester, boolean isLab) {
        if (requestedCode != null) {
            var byCodeOpt = subjectRepository.findBySubjectCode(requestedCode);
            if (byCodeOpt.isPresent()) {
                Subject existing = byCodeOpt.get();
                if (!existing.isActive()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Subject " + existing.getSubjectName() + " is inactive");
                }
                return existing;
            }
        }
        var existingOpt = subjectRepository.findAll().stream()
                .filter(s -> s.getSubjectName().equalsIgnoreCase(subjectName) && s.getSemester().equals(semester))
                .findFirst();
        if (existingOpt.isPresent()) {
            Subject existing = existingOpt.get();
            if (!existing.isActive()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Subject " + existing.getSubjectName() + " is inactive");
            }
            return existing;
        }
        Subject created = new Subject();
        String code = requestedCode != null && !subjectRepository.existsBySubjectCode(requestedCode)
                ? requestedCode.substring(0, Math.min(requestedCode.length(), 30))
                : generateUniqueSubjectCode(subjectName, semester);
        created.setSubjectCode(code);
        created.setSubjectName(subjectName);
        created.setSubjectType(isLab ? SubjectType.PRACTICAL : SubjectType.THEORY);
        created.setSemester(semester);
        created.setCredits(BigDecimal.valueOf(isLab ? 2.0 : 4.0));
        created.setActive(true);
        return subjectRepository.save(created);
    }

    private String generateUniqueSubjectCode(String subjectName, Integer semester) {
        String clean = subjectName.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        if (clean.isEmpty()) clean = "SUB";
        String base = clean.substring(0, Math.min(clean.length(), 10)) + "-S" + semester;
        var existingCodes = subjectRepository.findAll().stream()
                .map(s -> s.getSubjectCode().toUpperCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toSet());
        String candidate = base;
        int suffix = 1;
        while (existingCodes.contains(candidate)) {
            candidate = base.substring(0, Math.min(base.length(), 24)) + "-" + suffix++;
        }
        return candidate;
    }

    private void checkLabMatchForValidation(int rowIdx, String room, Long classSectionId, String academicYear, List<ValidationIssue> errors) {
        Lab lab = labRepository.findByNumberIgnoreCase(room)
                .or(() -> labRepository.findByNameIgnoreCase(room))
                .orElse(null);
        if (lab == null) return;
        if (!lab.isAvailable()) {
            errors.add(new ValidationIssue(rowIdx, "room", "ERROR",
                    "Lab " + lab.getName() + " (" + lab.getNumber() + ") is marked unavailable."));
        }
        long classStrength = studentClassAssignmentRepository.countByClassSection_IdAndAcademicYearAndActiveTrue(classSectionId, academicYear);
        if (lab.getCapacity() < classStrength) {
            errors.add(new ValidationIssue(rowIdx, "room", "ERROR",
                    "Lab capacity (" + lab.getCapacity() + ") is below class strength (" + classStrength + ")."));
        }
    }

    private void validateConfiguredLabIfMatched(String room, Long classSectionId, String academicYear) {
        Lab lab = labRepository.findByNumberIgnoreCase(room)
                .or(() -> labRepository.findByNameIgnoreCase(room))
                .orElse(null);
        if (lab == null) return;
        if (!lab.isAvailable()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Lab " + lab.getName() + " (" + lab.getNumber() + ") is marked unavailable"
            );
        }
        long classStrength = studentClassAssignmentRepository
                .countByClassSection_IdAndAcademicYearAndActiveTrue(classSectionId, academicYear);
        if (lab.getCapacity() < classStrength) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Lab capacity (" + lab.getCapacity() + ") is below class strength (" + classStrength + ")"
            );
        }
    }

    private void checkConflicts(
            String academicYear,
            TimetableEntryRequest request,
            Long classSectionId,
            String room,
            String batchName,
            Long excludeId
    ) {
        List<TimetableEntry> overlapping = timetableRepository.findOverlappingEntries(
                academicYear, request.dayOfWeek(), request.startTime(), request.endTime(), excludeId
        );

        for (TimetableEntry existing : overlapping) {
            if (existing.getFaculty().getId().equals(request.facultyId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Faculty conflict: " + existing.getFaculty().getUser().getFullName()
                                + " is already scheduled in " + existing.getRoom()
                                + " (" + existing.getStartTime() + " - " + existing.getEndTime() + ")"
                );
            }
            if (existing.getRoom().equalsIgnoreCase(room)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Room/Lab conflict: " + existing.getRoom()
                                + " is already booked for " + existing.getClassSection().getClassName()
                                + " (" + existing.getStartTime() + " - " + existing.getEndTime() + ")"
                );
            }
            if (existing.getClassSection().getId().equals(classSectionId)
                    && batchesOverlap(existing.getBatchName(), batchName)) {
                String existingBatch = existing.getBatchName();
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Class schedule conflict: " + existing.getClassSection().getClassName()
                                + (existingBatch != null ? " (" + existingBatch + ")" : "")
                                + " already has " + existing.getSubject().getSubjectCode()
                                + " (" + existing.getStartTime() + " - " + existing.getEndTime() + ")"
                );
            }
        }
    }

    private boolean batchesOverlap(String b1, String b2) {
        String n1 = trimToEmpty(b1);
        String n2 = trimToEmpty(b2);
        return n1.isEmpty() || n2.isEmpty() || n1.equalsIgnoreCase(n2);
    }

    private boolean timesOverlap(LocalTime s1, LocalTime e1, LocalTime s2, LocalTime e2) {
        return s1.isBefore(e2) && e1.isAfter(s2);
    }

    private DayOfWeek parseDayOfWeek(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return DayOfWeek.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private LocalTime parseLocalTime(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalTime.parse(raw.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}

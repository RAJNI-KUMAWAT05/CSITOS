package com.csitos.timetable.controller;

import com.csitos.faculty.repository.FacultyRepository;
import com.csitos.timetable.dto.TimetableEntryRequest;
import com.csitos.timetable.dto.TimetableEntryResponse;
import com.csitos.timetable.entity.TimetableEntry;
import com.csitos.timetable.entity.TimetableUpload;
import com.csitos.timetable.ocr.TesseractOcrEngine;
import com.csitos.timetable.ocr.TesseractOcrEngine.OcrResult;
import com.csitos.timetable.ocr.TimetableImagePreprocessor;
import com.csitos.timetable.ocr.TimetableImagePreprocessor.PreprocessedImage;
import com.csitos.timetable.ocr.TimetableStructureExtractor;
import com.csitos.timetable.ocr.TimetableStructureExtractor.ExtractedRow;
import com.csitos.timetable.repository.TimetableEntryRepository;
import com.csitos.timetable.repository.TimetableUploadRepository;
import com.csitos.timetable.service.TimetableService;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/timetable/uploads")
public class TimetableUploadController {

    private final TimetableUploadRepository repository;
    private final TimetableEntryRepository entryRepository;
    private final TimetableService timetableService;
    private final FacultyRepository facultyRepository;
    private final TimetableImagePreprocessor preprocessor;
    private final TesseractOcrEngine ocrEngine;
    private final TimetableStructureExtractor structureExtractor;
    private final ZoneId zone;

    public TimetableUploadController(
            TimetableUploadRepository repository,
            TimetableEntryRepository entryRepository,
            TimetableService timetableService,
            FacultyRepository facultyRepository,
            TimetableImagePreprocessor preprocessor,
            TesseractOcrEngine ocrEngine,
            TimetableStructureExtractor structureExtractor,
            @Value("${app.time-zone:Asia/Kolkata}") String timeZone
    ) {
        this.repository = repository;
        this.entryRepository = entryRepository;
        this.timetableService = timetableService;
        this.facultyRepository = facultyRepository;
        this.preprocessor = preprocessor;
        this.ocrEngine = ocrEngine;
        this.structureExtractor = structureExtractor;
        this.zone = ZoneId.of(timeZone);
    }

    public record DraftRow(
            String academicYear,
            String semester,
            String className,
            String subjectCode,
            String subject,
            String faculty,
            String day,
            String startTime,
            String endTime,
            String room,
            String sessionType,
            boolean labRequired,
            Map<String, Double> confidence,
            List<String> uncertainFields,
            boolean needsReview
    ) {
        static DraftRow from(ExtractedRow r) {
            return new DraftRow(
                    r.academicYear(), r.semester(), r.className(), r.subjectCode(), r.subject(),
                    r.faculty(), r.day(), r.startTime(), r.endTime(), r.room(), r.sessionType(),
                    r.labRequired(), r.confidence(), r.uncertainFields(), r.needsReview()
            );
        }

        static DraftRow fromEntry(TimetableEntry e) {
            boolean isLab = e.getLabAllocation() != null
                    || "PRACTICAL".equals(e.getSubject().getSubjectType().name());
            return new DraftRow(
                    e.getAcademicYear(),
                    String.valueOf(e.getSemester()),
                    e.getClassSection().getClassName(),
                    e.getSubject().getSubjectCode(),
                    e.getSubject().getSubjectName(),
                    e.getFaculty().getUser().getFullName(),
                    e.getDayOfWeek().name(),
                    e.getStartTime().toString().substring(0, 5),
                    e.getEndTime().toString().substring(0, 5),
                    e.getRoom(),
                    isLab ? "LAB" : "LECTURE",
                    isLab,
                    Map.of("className", 1.0, "subject", 1.0, "faculty", 1.0, "day", 1.0, "startTime", 1.0, "endTime", 1.0, "room", 1.0),
                    List.of(),
                    false
            );
        }
    }

    public record UploadResponse(
            Long id,
            String fileName,
            String status,
            String academicYear,
            Integer semester,
            String publishedBy,
            LocalDateTime publishedAt,
            LocalDateTime uploadedAt,
            String rawText,
            String extractedText,
            List<String> reviewNotes,
            List<DraftRow> rows
    ) {}

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> upload(
            @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "academicYear", required = false) String academicYear,
            @RequestParam(value = "semester", required = false) Integer semester,
            MultipartHttpServletRequest multipartRequest
    ) throws IOException {
        MultipartFile resolved = resolveUploadedFile(file, multipartRequest);
        if (resolved == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a timetable image or PDF in the 'file' field");
        }
        if (resolved.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected timetable file is empty");
        }
        if (resolved.getSize() > 15 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Timetable files must be 15 MB or smaller");
        }

        String fileName = Objects.requireNonNullElse(resolved.getOriginalFilename(), "timetable");
        String type = normalizeMediaType(resolved.getContentType(), fileName);
        if (type == null) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only image and PDF timetable files are supported");
        }

        byte[] fileBytes = resolved.getBytes();
        String rawText = "";
        List<String> notes = new ArrayList<>();
        List<DraftRow> draftRows = List.of();
        String detectedYear = academicYear != null && !academicYear.isBlank() ? academicYear.trim() : null;
        Integer detectedSemester = semester;

        if (type.startsWith("image/")) {
            PreprocessedImage preprocessed = preprocessor.preprocess(fileBytes);
            OcrResult ocr = ocrEngine.extractTsv(preprocessed.pngBytes());
            rawText = ocr.rawText();

            List<String> knownFaculty = facultyRepository.findAllByOrderByEmployeeIdAsc().stream()
                    .map(f -> f.getUser().getFullName())
                    .toList();
            List<ExtractedRow> extracted = structureExtractor.extract(
                    ocr.words(), preprocessed.gridBounds(), rawText, knownFaculty
            );
            draftRows = extracted.stream().map(DraftRow::from).toList();

            if (detectedYear == null && !extracted.isEmpty() && !extracted.get(0).academicYear().isBlank()) {
                detectedYear = extracted.get(0).academicYear();
            }
            if (detectedSemester == null && !extracted.isEmpty() && extracted.get(0).semester().matches("[1-8]")) {
                detectedSemester = Integer.valueOf(extracted.get(0).semester());
            }

            if (rawText.isBlank()) {
                notes.add("Tesseract OCR ran successfully, but no readable text was detected in the image.");
            } else if (draftRows.isEmpty()) {
                notes.add("OCR extracted raw text, but no structured weekday/time-slot rows were detected. Review the raw OCR output and add rows manually.");
            } else {
                long reviewCount = draftRows.stream().filter(DraftRow::needsReview).count();
                notes.add(String.format(
                        Locale.ROOT,
                        "Extracted %d structured row(s) via Tesseract OCR (%d marked for review). Validate and save as draft or approve to publish.",
                        draftRows.size(), reviewCount
                ));
            }
        } else {
            notes.add("PDF uploaded. Direct OCR runs on image files; use the PDF preview and enter rows manually.");
        }

        TimetableUpload upload = new TimetableUpload();
        upload.setFileName(fileName);
        upload.setContentType(type);
        upload.setContent(fileBytes);
        upload.setStatus("REVIEW_REQUIRED");
        upload.setAcademicYear(detectedYear);
        upload.setSemester(detectedSemester);
        upload.setExtractedText(rawText);
        upload = repository.save(upload);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toResponse(upload, notes, draftRows));
    }

    @GetMapping
    public List<UploadResponse> list() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(TimetableUpload::getUploadedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(u -> {
                    String raw = Objects.requireNonNullElse(u.getExtractedText(), "");
                    List<TimetableEntry> linkedEntries = entryRepository.findByUploadIdOrderByDayOfWeekAscStartTimeAsc(u.getId());
                    List<DraftRow> rows = !linkedEntries.isEmpty()
                            ? linkedEntries.stream().map(DraftRow::fromEntry).toList()
                            : structureExtractor.parseDelimitedLines(raw).stream().map(DraftRow::from).toList();
                    String note = "PUBLISHED".equals(u.getStatus())
                            ? "Published schedule (" + linkedEntries.size() + " entries)."
                            : "Review required; OCR is never published automatically.";
                    return toResponse(u, List.of(note), rows);
                })
                .toList();
    }

    @PostMapping("/{id}/entries/drafts")
    public ResponseEntity<List<TimetableEntryResponse>> createDrafts(
            @PathVariable Long id,
            @Valid @RequestBody List<@Valid TimetableEntryRequest> entries
    ) {
        TimetableUpload upload = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload not found"));
        if (entries.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add at least one reviewed timetable row");
        }
        if ("PUBLISHED".equals(upload.getStatus())
                && entryRepository.findByUploadIdOrderByDayOfWeekAscStartTimeAsc(id).stream().anyMatch(TimetableEntry::isPublished)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Unpublish this timetable before overwriting saved drafts.");
        }
        List<TimetableEntryResponse> created = timetableService.saveUploadDrafts(id, entries);
        upload.setStatus("DRAFT");
        upload.setAcademicYear(entries.get(0).academicYear());
        upload.setSemester(entries.get(0).semester());
        repository.save(upload);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/{id}/publish")
    public ResponseEntity<List<TimetableEntryResponse>> publishUpload(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody List<@Valid TimetableEntryRequest> entries
    ) {
        TimetableUpload upload = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload not found"));
        if (entries.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add at least one reviewed timetable row before publishing");
        }
        String actor = authentication != null ? authentication.getName() : null;
        List<TimetableEntryResponse> published = timetableService.publishUpload(id, entries, actor);
        upload.setStatus("PUBLISHED");
        upload.setAcademicYear(entries.get(0).academicYear());
        upload.setSemester(entries.get(0).semester());
        upload.setPublishedBy(actor);
        upload.setPublishedAt(LocalDateTime.now(zone));
        repository.save(upload);
        return ResponseEntity.ok(published);
    }

    @PatchMapping("/{id}/unpublish")
    public ResponseEntity<List<TimetableEntryResponse>> unpublishUpload(
            Authentication authentication,
            @PathVariable Long id
    ) {
        TimetableUpload upload = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload not found"));
        String actor = authentication != null ? authentication.getName() : null;
        List<TimetableEntryResponse> entries = timetableService.unpublishUpload(id, actor);
        upload.setStatus("UNPUBLISHED");
        repository.save(upload);
        return ResponseEntity.ok(entries);
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> file(@PathVariable Long id) {
        var u = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload not found"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(u.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + u.getFileName().replace("\"", "") + "\"")
                .body(u.getContent());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload not found");
        }
        repository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private UploadResponse toResponse(TimetableUpload u, List<String> notes, List<DraftRow> rows) {
        String raw = Objects.requireNonNullElse(u.getExtractedText(), "");
        return new UploadResponse(
                u.getId(), u.getFileName(), u.getStatus(), u.getAcademicYear(), u.getSemester(),
                u.getPublishedBy(), u.getPublishedAt(), u.getUploadedAt(), raw, raw, notes, rows
        );
    }

    private MultipartFile resolveUploadedFile(MultipartFile primary, MultipartHttpServletRequest request) {
        if (primary != null) return primary;
        if (request == null) return null;
        for (String key : List.of("file", "image", "timetable", "document")) {
            MultipartFile candidate = request.getFile(key);
            if (candidate != null) return candidate;
        }
        return request.getFileMap().values().stream().findFirst().orElse(null);
    }

    private String normalizeMediaType(String rawContentType, String fileName) {
        String type = rawContentType == null ? "" : rawContentType.trim().toLowerCase(Locale.ROOT);
        if (type.startsWith("image/") || type.equals("application/pdf")) {
            return type;
        }
        String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".png")) return "image/png";
        if (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) return "image/jpeg";
        if (lowerName.endsWith(".webp")) return "image/webp";
        if (lowerName.endsWith(".gif")) return "image/gif";
        if (lowerName.endsWith(".bmp")) return "image/bmp";
        if (lowerName.endsWith(".pdf")) return "application/pdf";
        return null;
    }
}

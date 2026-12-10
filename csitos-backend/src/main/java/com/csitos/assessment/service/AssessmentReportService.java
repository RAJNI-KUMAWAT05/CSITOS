package com.csitos.assessment.service;

import com.csitos.assessment.dto.AssessmentReportResponse;
import com.csitos.assessment.dto.AssessmentReportRow;
import com.csitos.assessment.dto.AssessmentResponse;
import com.csitos.assessment.dto.EligibleStudentResponse;
import com.csitos.assessment.dto.TopStudentReportRow;
import com.csitos.assessment.entity.AssessmentType;
import com.csitos.assessment.entity.StudentMarks;
import com.csitos.assessment.repository.StudentMarksRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssessmentReportService {
    private final AssessmentService assessmentService;
    private final StudentMarksRepository marksRepository;

    public AssessmentReportService(AssessmentService assessmentService, StudentMarksRepository marksRepository) {
        this.assessmentService = assessmentService;
        this.marksRepository = marksRepository;
    }

    @Transactional(readOnly = true)
    public AssessmentReportResponse report(String email, Long classId, Long subjectId, String academicYear,
                                           Integer semester, AssessmentType type, BigDecimal minimumMarks,
                                           BigDecimal maximumMarks, BigDecimal minimumPercent,
                                           BigDecimal maximumPercent, String search, String direction,
                                           BigDecimal aboveThreshold, BigDecimal belowThreshold,
                                           BigDecimal abovePercent, BigDecimal belowPercent, Integer topCount) {
        int count = topCount == null ? 5 : Math.max(1, Math.min(topCount, 100));
        List<AssessmentResponse> assessments = assessmentService.list(email, false).stream()
                .filter(a -> classId == null || classId.equals(a.classId()))
                .filter(a -> subjectId == null || subjectId.equals(a.subjectId()))
                .filter(a -> academicYear == null || academicYear.equals(a.academicYear()))
                .filter(a -> semester == null || semester.equals(a.semester()))
                .filter(a -> type == null || type == a.assessmentType())
                .toList();

        List<AssessmentReportRow> rows = new ArrayList<>();
        for (AssessmentResponse assessment : assessments) {
            Map<Long, StudentMarks> marks = new HashMap<>();
            marksRepository.findByAssessment_Id(assessment.id())
                    .forEach(value -> marks.put(value.getStudent().getId(), value));
            for (EligibleStudentResponse student : assessmentService.eligibleStudents(assessment.id(), email, false)) {
                StudentMarks mark = marks.get(student.studentId());
                BigDecimal obtained = mark == null ? null : mark.getObtainedMarks();
                BigDecimal percent = obtained == null ? null : obtained.multiply(BigDecimal.valueOf(100))
                        .divide(assessment.maximumMarks(), 2, RoundingMode.HALF_UP);
                if (obtained == null && (minimumMarks != null || maximumMarks != null
                        || minimumPercent != null || maximumPercent != null)) continue;
                if (obtained != null && minimumMarks != null && obtained.compareTo(minimumMarks) < 0) continue;
                if (obtained != null && maximumMarks != null && obtained.compareTo(maximumMarks) > 0) continue;
                if (percent != null && minimumPercent != null && percent.compareTo(minimumPercent) < 0) continue;
                if (percent != null && maximumPercent != null && percent.compareTo(maximumPercent) > 0) continue;
                if (search != null && !search.isBlank()
                        && !(student.fullName().toLowerCase().contains(search.trim().toLowerCase())
                        || student.enrollmentNumber().toLowerCase().contains(search.trim().toLowerCase()))) continue;
                rows.add(new AssessmentReportRow(assessment.id(), assessment.assessmentType().name(), assessment.assessmentName(),
                        assessment.assessmentType(), assessment.academicYear(), assessment.semester(),
                        assessment.className(), assessment.subjectId(), assessment.subjectCode(),
                        assessment.subjectName(), student.studentId(), student.enrollmentNumber(),
                        student.fullName(), obtained, assessment.maximumMarks(), percent,
                        mark == null ? "NO_MARKS" : assessment.published() ? "PUBLISHED" : "UNPUBLISHED"));
            }
        }

        Comparator<AssessmentReportRow> sort = "desc".equalsIgnoreCase(direction)
                ? Comparator.comparing(AssessmentReportRow::obtainedMarks,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                : Comparator.comparing(AssessmentReportRow::obtainedMarks,
                        Comparator.nullsLast(Comparator.naturalOrder()));
        rows.sort(sort.thenComparing(AssessmentReportRow::studentName, String.CASE_INSENSITIVE_ORDER));
        List<BigDecimal> scored = rows.stream().map(AssessmentReportRow::obtainedMarks)
                .filter(value -> value != null).toList();
        BigDecimal average = scored.isEmpty() ? null : scored.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(scored.size()), 2, RoundingMode.HALF_UP);
        BigDecimal highest = scored.stream().max(Comparator.naturalOrder()).orElse(null);
        BigDecimal lowest = scored.stream().min(Comparator.naturalOrder()).orElse(null);
        long above = aboveThreshold == null ? 0 : scored.stream().filter(value -> value.compareTo(aboveThreshold) > 0).count();
        long below = belowThreshold == null ? 0 : scored.stream().filter(value -> value.compareTo(belowThreshold) < 0).count();
        long abovePercentage = abovePercent == null ? 0 : rows.stream().map(AssessmentReportRow::percentage)
                .filter(value -> value != null && value.compareTo(abovePercent) > 0).count();
        long belowPercentage = belowPercent == null ? 0 : rows.stream().map(AssessmentReportRow::percentage)
                .filter(value -> value != null && value.compareTo(belowPercent) < 0).count();
        List<TopStudentReportRow> top = rows.stream().filter(row -> row.percentage() != null)
                .collect(Collectors.groupingBy(AssessmentReportRow::studentId))
                .values().stream().map(studentRows -> {
                    AssessmentReportRow first = studentRows.getFirst();
                    BigDecimal averagePercentage = studentRows.stream().map(AssessmentReportRow::percentage)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .divide(BigDecimal.valueOf(studentRows.size()), 2, RoundingMode.HALF_UP);
                    return new TopStudentReportRow(first.studentId(), first.enrollmentNumber(),
                            first.studentName(), averagePercentage);
                }).sorted(Comparator.comparing(TopStudentReportRow::averagePercentage).reversed())
                .limit(count).toList();
        return new AssessmentReportResponse(rows, top, count, average, highest, lowest, above, below,
                abovePercentage, belowPercentage);
    }
}

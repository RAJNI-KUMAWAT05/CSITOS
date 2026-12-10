package com.csitos.timetable.ocr;

import com.csitos.timetable.ocr.TesseractOcrEngine.OcrWord;
import com.csitos.timetable.ocr.TimetableImagePreprocessor.GridBounds;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class TimetableStructureExtractor {

    public record ExtractedRow(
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
    ) {}

    private record DayColumn(String day, int headerTop, int headerBottom, int centerX, int left, int right, double confidence) {}
    private record TimeSlotRow(String startTime, String endTime, int centerY, int top, int bottom, int maxRightX, double confidence) {}
    private record TimeColumn(String startTime, String endTime, int headerTop, int headerBottom, int centerX, int left, int right, double confidence) {}
    private record DayRow(String day, int centerY, int top, int bottom, int maxRightX, double confidence) {}

    private record HeaderMetadata(String academicYear, String semester, String className, String defaultRoom) {}
    private record LegendInfo(Map<String, String> subjectByCode, Map<String, String> facultyByAbbr, int legendStartY) {}

    private static final Map<String, String> DAY_ALIASES = Map.ofEntries(
            Map.entry("MON", "MONDAY"), Map.entry("MONDAY", "MONDAY"),
            Map.entry("TUE", "TUESDAY"), Map.entry("TUES", "TUESDAY"), Map.entry("TUESDAY", "TUESDAY"),
            Map.entry("WED", "WEDNESDAY"), Map.entry("WEDS", "WEDNESDAY"), Map.entry("WEDNESDAY", "WEDNESDAY"),
            Map.entry("THU", "THURSDAY"), Map.entry("THUR", "THURSDAY"), Map.entry("THURS", "THURSDAY"), Map.entry("THURSDAY", "THURSDAY"),
            Map.entry("FRI", "FRIDAY"), Map.entry("FRIDAY", "FRIDAY"),
            Map.entry("SAT", "SATURDAY"), Map.entry("SATURDAY", "SATURDAY"),
            Map.entry("SUN", "SUNDAY"), Map.entry("SUNDAY", "SUNDAY")
    );

    private static final Map<String, String> ROMAN_SEMESTERS = Map.ofEntries(
            Map.entry("I", "1"), Map.entry("II", "2"), Map.entry("III", "3"), Map.entry("IV", "4"),
            Map.entry("V", "5"), Map.entry("VI", "6"), Map.entry("VII", "7"), Map.entry("VIII", "8")
    );

    private static final Pattern TIME_RANGE_PATTERN = Pattern.compile(
            "(\\d{1,2}[:.;]\\d{2}(?:\\s*[AP]M)?)\\s*(?:-|–|—|to|TO)\\s*(\\d{1,2}[:.;]\\d{2}(?:\\s*[AP]M)?)"
    );
    private static final Pattern ROOM_LINE_PATTERN = Pattern.compile(
            "(?i)(?:\\b(?:room|rm|lr|cr|lab|sci\\.?\\s*lab|hall|center|centre|studio|gymnasium|auditorium|block)\\b|(?:LR|LAB|CR|RM)-\\s*\\d+|\\b[RLCB]-\\d{2,4}[A-Z]?)"
    );
    private static final Pattern EXPLICIT_ROOM_PREFIX_PATTERN = Pattern.compile(
            "(?i)^(?:room|rm|lr|cr|lab|hall|studio|gymnasium|auditorium|block|[RLCB]-\\d{2,4}[A-Z]?)\\b"
    );
    private static final Pattern FACULTY_LINE_PATTERN = Pattern.compile(
            "(?i)^(?:dr\\.?|prof\\.?|mr\\.?|ms\\.?|mrs\\.?|faculty\\s*:)\\s*\\S.*"
    );
    private static final Pattern FACULTY_INITIALS_PATTERN = Pattern.compile(
            "^[A-Z]{2,4}(?:/[A-Z]{2,4})*$"
    );
    private static final Pattern CLASS_LINE_PATTERN = Pattern.compile(
            "(?i)^(?:class\\s*:?\\s*([A-Z0-9-]+)|([A-Z]{2,5}-\\d{1,3}[A-Z]?))$"
    );
    private static final Pattern SUBJECT_CODE_PATTERN = Pattern.compile(
            "\\b([A-Z]{2,6}-?\\d{2,4}(?:\\([A-Z]\\))*)\\b"
    );
    private static final Pattern LAB_KEYWORD_PATTERN = Pattern.compile(
            "(?i)\\b(lab|laboratory|practical|workshop|training)\\b|\\bLab[-\\s]?\\d+"
    );
    private static final Pattern BREAK_CELL_PATTERN = Pattern.compile(
            "(?i)\\b(lunch|recess|break)\\b|^[LUNCH\\s]{5,12}$"
    );

    public List<ExtractedRow> extract(
            List<OcrWord> words,
            GridBounds gridBounds,
            String rawText,
            List<String> knownFacultyNames
    ) {
        if (words != null && !words.isEmpty()) {
            HeaderMetadata meta = extractHeaderMetadata(words);
            LegendInfo legend = extractLegendInfo(words);

            // Filter out legend footer words before grid extraction if a legend table was detected below the grid
            List<OcrWord> gridWords = legend.legendStartY() > 0
                    ? words.stream().filter(w -> w.top() < legend.legendStartY() - 5).toList()
                    : words;

            List<ExtractedRow> dayHeaderRows = extractDayColumnsByTimeRows(gridWords, gridBounds, knownFacultyNames, meta, legend);
            List<ExtractedRow> timeHeaderRows = extractTimeColumnsByDayRows(gridWords, gridBounds, knownFacultyNames, meta, legend);

            if (!dayHeaderRows.isEmpty() || !timeHeaderRows.isEmpty()) {
                return timeHeaderRows.size() > dayHeaderRows.size() ? timeHeaderRows : dayHeaderRows;
            }
        }

        return parseDelimitedLines(rawText);
    }

    /**
     * Orientation A: Weekday columns across the top header, time-slot rows down the left axis.
     */
    private List<ExtractedRow> extractDayColumnsByTimeRows(
            List<OcrWord> words,
            GridBounds gridBounds,
            List<String> knownFacultyNames,
            HeaderMetadata meta,
            LegendInfo legend
    ) {
        List<DayColumn> dayColumns = detectWeekdayColumns(words, gridBounds);
        if (dayColumns.size() < 2) {
            return List.of();
        }

        int headerBottom = dayColumns.stream().mapToInt(DayColumn::headerBottom).max().orElse(0);
        int firstColLeft = dayColumns.get(0).left();
        int timeSearchLimitX = firstColLeft > 80
                ? firstColLeft
                : Math.min(dayColumns.get(0).centerX() - 10, dayColumns.size() >= 2 ? dayColumns.get(1).left() : dayColumns.get(0).right());
        List<TimeSlotRow> timeRows = detectTimeSlotRows(words, headerBottom, timeSearchLimitX, gridBounds);
        if (timeRows.isEmpty()) {
            return List.of();
        }

        int timeAxisMaxRight = timeRows.stream().mapToInt(TimeSlotRow::maxRightX).max().orElse(0);
        if (timeAxisMaxRight > 0 && dayColumns.get(0).left() <= timeAxisMaxRight) {
            DayColumn first = dayColumns.get(0);
            int adjustedLeft = Math.min(first.centerX() - 10, timeAxisMaxRight + 2);
            dayColumns = new ArrayList<>(dayColumns);
            dayColumns.set(0, new DayColumn(
                    first.day(), first.headerTop(), first.headerBottom(), first.centerX(),
                    Math.max(first.left(), adjustedLeft), first.right(), first.confidence()
            ));
        }

        List<ExtractedRow> results = new ArrayList<>();
        for (TimeSlotRow row : timeRows) {
            for (DayColumn col : dayColumns) {
                List<OcrWord> cellWords = words.stream()
                        .filter(w -> w.centerY() >= row.top() && w.centerY() <= row.bottom())
                        .filter(w -> w.centerX() >= col.left() && w.centerX() <= col.right())
                        .filter(w -> w.left() > timeAxisMaxRight - 4)
                        .filter(w -> w.top() > headerBottom - 4)
                        .filter(w -> !isNoiseToken(w.text()))
                        .sorted(Comparator.comparingInt(OcrWord::top).thenComparingInt(OcrWord::left))
                        .toList();

                if (cellWords.isEmpty()) {
                    continue;
                }

                ExtractedRow rowEntry = buildCellEntry(
                        cellWords, col.day(), col.confidence(),
                        row.startTime(), row.endTime(), row.confidence(),
                        knownFacultyNames, meta, legend
                );
                if (rowEntry != null) {
                    results.add(rowEntry);
                }
            }
        }
        return results;
    }

    /**
     * Orientation B: Time-slot columns across the top header, weekday rows down the left axis
     * (standard engineering/department timetable matrix layout).
     */
    private List<ExtractedRow> extractTimeColumnsByDayRows(
            List<OcrWord> words,
            GridBounds gridBounds,
            List<String> knownFacultyNames,
            HeaderMetadata meta,
            LegendInfo legend
    ) {
        List<TimeColumn> timeCols = detectTimeSlotColumns(words, gridBounds);
        if (timeCols.size() < 2) {
            return List.of();
        }

        int timeHeaderBottom = timeCols.stream().mapToInt(TimeColumn::headerBottom).max().orElse(0);
        int daySearchMaxX = Math.max(40, timeCols.get(0).left() + 45);
        List<DayRow> dayRows = detectWeekdayRows(words, timeHeaderBottom, daySearchMaxX, gridBounds);
        if (dayRows.size() < 2) {
            return List.of();
        }

        // Skip any Roman numeral period sub-header row (I, II, III, IV...) located between time headers and the first day row
        int firstDayTop = dayRows.get(0).top();
        int gridContentTop = Math.max(timeHeaderBottom, firstDayTop - 5);
        int dayAxisMaxRight = dayRows.stream().mapToInt(DayRow::maxRightX).max().orElse(0);

        List<ExtractedRow> results = new ArrayList<>();
        for (DayRow row : dayRows) {
            for (int c = 0; c < timeCols.size(); c++) {
                TimeColumn col = timeCols.get(c);
                List<OcrWord> cellWords = words.stream()
                        .filter(w -> w.centerY() >= row.top() && w.centerY() <= row.bottom())
                        .filter(w -> w.top() > gridContentTop)
                        .filter(w -> w.centerX() >= col.left() && w.centerX() <= col.right())
                        .filter(w -> w.left() > dayAxisMaxRight - 4)
                        .filter(w -> !isNoiseToken(w.text()))
                        .sorted(Comparator.comparingInt(OcrWord::top).thenComparingInt(OcrWord::left))
                        .toList();

                if (cellWords.isEmpty()) {
                    continue;
                }

                String rawCell = cellWords.stream().map(OcrWord::text).reduce((a, b) -> a + " " + b).orElse("");
                if (BREAK_CELL_PATTERN.matcher(rawCell.trim()).matches() || isVerticalBreakWord(cellWords)) {
                    continue;
                }

                ExtractedRow rowEntry = buildCellEntry(
                        cellWords, row.day(), row.confidence(),
                        col.startTime(), col.endTime(), col.confidence(),
                        knownFacultyNames, meta, legend
                );
                if (rowEntry != null) {
                    results.add(rowEntry);
                }
            }
        }
        return results;
    }

    private boolean isVerticalBreakWord(List<OcrWord> cellWords) {
        String compact = cellWords.stream().map(OcrWord::text).reduce("", String::concat)
                .replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
        return compact.equals("LUNCH") || compact.equals("BREAK") || compact.equals("RECESS") || compact.equals("LUNCHBREAK");
    }

    private List<DayColumn> detectWeekdayColumns(List<OcrWord> words, GridBounds gridBounds) {
        List<OcrWord> dayHits = new ArrayList<>();
        Map<OcrWord, String> matchedDays = new LinkedHashMap<>();
        for (OcrWord w : words) {
            String day = matchDayToken(w.text());
            if (day != null) {
                dayHits.add(w);
                matchedDays.put(w, day);
            }
        }
        if (dayHits.size() < 2) {
            return List.of();
        }

        List<OcrWord> bestCluster = List.of();
        for (OcrWord anchor : dayHits) {
            int band = Math.max(24, anchor.height() * 2);
            List<OcrWord> cluster = dayHits.stream()
                    .filter(w -> Math.abs(w.centerY() - anchor.centerY()) <= band)
                    .toList();
            if (cluster.size() > bestCluster.size()) {
                bestCluster = cluster;
            }
        }
        if (bestCluster.size() < 2) {
            return List.of();
        }

        Map<String, OcrWord> uniqueByDay = new LinkedHashMap<>();
        bestCluster.stream()
                .sorted(Comparator.comparingInt(OcrWord::left))
                .forEach(w -> uniqueByDay.putIfAbsent(matchedDays.get(w), w));

        List<OcrWord> orderedHeaders = uniqueByDay.values().stream()
                .sorted(Comparator.comparingInt(OcrWord::centerX))
                .toList();
        if (orderedHeaders.size() < 2) {
            return List.of();
        }

        int imageMaxX = words.stream().mapToInt(OcrWord::right).max().orElse(2000) + 50;
        List<DayColumn> cols = new ArrayList<>();
        for (int i = 0; i < orderedHeaders.size(); i++) {
            OcrWord curr = orderedHeaders.get(i);
            String day = matchedDays.get(curr);
            int prevMid = i == 0
                    ? Math.max(0, curr.left() - estimateHalfSpan(orderedHeaders, true))
                    : (orderedHeaders.get(i - 1).centerX() + curr.centerX()) / 2;
            int nextMid = i == orderedHeaders.size() - 1
                    ? Math.min(imageMaxX, curr.right() + estimateHalfSpan(orderedHeaders, true))
                    : (curr.centerX() + orderedHeaders.get(i + 1).centerX()) / 2;

            if (gridBounds != null && !gridBounds.colBoundaries().isEmpty()) {
                prevMid = snapToNearest(prevMid, gridBounds.colBoundaries(), Math.max(30, (nextMid - prevMid) / 4));
                nextMid = snapToNearest(nextMid, gridBounds.colBoundaries(), Math.max(30, (nextMid - prevMid) / 4));
            }

            double conf = Math.min(0.98, Math.max(0.45, curr.confidence() / 100.0));
            cols.add(new DayColumn(day, curr.top(), curr.bottom(), curr.centerX(), prevMid, nextMid, conf));
        }
        return cols;
    }

    private List<TimeColumn> detectTimeSlotColumns(List<OcrWord> words, GridBounds gridBounds) {
        record TimeHit(OcrWord word, String start, String end, int top, int bottom, int centerX, int left, int right, double conf) {}

        // First find horizontal rows that contain multiple time-range tokens
        List<OcrWord> timeLike = words.stream()
                .filter(w -> isTimeRangeToken(w.text()) || isTimeAxisToken(w.text()))
                .sorted(Comparator.comparingInt(OcrWord::top).thenComparingInt(OcrWord::left))
                .toList();
        if (timeLike.isEmpty()) {
            return List.of();
        }

        // Group into horizontal bands by centerY
        List<List<OcrWord>> horizontalBands = groupIntoLines(timeLike);
        List<TimeHit> bestRowHits = List.of();

        for (List<OcrWord> band : horizontalBands) {
            List<TimeHit> hits = new ArrayList<>();
            int i = 0;
            while (i < band.size()) {
                OcrWord w = band.get(i);
                String[] direct = extractTimeRange(w.text());
                if (direct != null) {
                    hits.add(new TimeHit(w, direct[0], direct[1], w.top(), w.bottom(), w.centerX(), w.left(), w.right(),
                            Math.min(0.98, Math.max(0.45, w.confidence() / 100.0))));
                    i++;
                    continue;
                }
                // Try joining consecutive close tokens inside the same cell header (e.g. "10:30" "-" "11:20")
                if (i + 1 < band.size() && band.get(i + 1).left() - w.right() <= Math.max(40, w.height() * 2)) {
                    String pairText = w.text() + " " + band.get(i + 1).text();
                    String[] pair = extractTimeRange(pairText);
                    if (pair == null && i + 2 < band.size()
                            && band.get(i + 2).left() - band.get(i + 1).right() <= Math.max(40, w.height() * 2)) {
                        String tripleText = pairText + " " + band.get(i + 2).text();
                        String[] triple = extractTimeRange(tripleText);
                        if (triple != null) {
                            OcrWord last = band.get(i + 2);
                            hits.add(new TimeHit(w, triple[0], triple[1],
                                    Math.min(w.top(), last.top()), Math.max(w.bottom(), last.bottom()),
                                    (w.left() + last.right()) / 2, w.left(), last.right(),
                                    Math.min(0.98, Math.max(0.45, w.confidence() / 100.0))));
                            i += 3;
                            continue;
                        }
                    } else if (pair != null) {
                        OcrWord next = band.get(i + 1);
                        hits.add(new TimeHit(w, pair[0], pair[1],
                                Math.min(w.top(), next.top()), Math.max(w.bottom(), next.bottom()),
                                (w.left() + next.right()) / 2, w.left(), next.right(),
                                Math.min(0.98, Math.max(0.45, w.confidence() / 100.0))));
                        i += 2;
                        continue;
                    }
                }
                i++;
            }
            if (hits.size() > bestRowHits.size()) {
                bestRowHits = hits;
            }
        }

        if (bestRowHits.size() < 2) {
            return List.of();
        }

        bestRowHits = bestRowHits.stream().sorted(Comparator.comparingInt(TimeHit::centerX)).toList();

        // Normalize 12h college schedules left-to-right (e.g., 10:30, 11:20, 12:10, 01:00 -> 13:00, 01:50 -> 13:50)
        List<String[]> normalizedTimes = normalizeMonotonicSchedule(bestRowHits.stream()
                .map(h -> new String[]{h.start(), h.end()})
                .toList());

        List<OcrWord> anchors = bestRowHits.stream().map(TimeHit::word).toList();
        int halfSpan = estimateHalfSpan(anchors, true);
        int imageMaxX = words.stream().mapToInt(OcrWord::right).max().orElse(2400) + 50;

        List<TimeColumn> cols = new ArrayList<>();
        for (int i = 0; i < bestRowHits.size(); i++) {
            TimeHit curr = bestRowHits.get(i);
            String start = normalizedTimes.get(i)[0];
            String end = normalizedTimes.get(i)[1];
            int left = i == 0
                    ? Math.max(0, curr.left() - halfSpan / 2)
                    : (bestRowHits.get(i - 1).centerX() + curr.centerX()) / 2;
            int right = i == bestRowHits.size() - 1
                    ? Math.min(imageMaxX, curr.right() + halfSpan / 2)
                    : (curr.centerX() + bestRowHits.get(i + 1).centerX()) / 2;

            if (gridBounds != null && !gridBounds.colBoundaries().isEmpty()) {
                left = snapToNearest(left, gridBounds.colBoundaries(), Math.max(30, (right - left) / 3));
                right = snapToNearest(right, gridBounds.colBoundaries(), Math.max(30, (right - left) / 3));
            }
            cols.add(new TimeColumn(start, end, curr.top(), curr.bottom(), curr.centerX(), left, right, curr.conf()));
        }
        return cols;
    }

    private List<DayRow> detectWeekdayRows(
            List<OcrWord> words,
            int headerBottom,
            int maxLeftAxisX,
            GridBounds gridBounds
    ) {
        List<OcrWord> hits = new ArrayList<>();
        Map<OcrWord, String> dayMap = new LinkedHashMap<>();
        for (OcrWord w : words) {
            if (w.top() <= headerBottom - 5) continue;
            if (w.centerX() > maxLeftAxisX + 40) continue;
            String day = matchDayToken(w.text());
            if (day != null) {
                hits.add(w);
                dayMap.put(w, day);
            }
        }
        if (hits.size() < 2) {
            return List.of();
        }

        // Deduplicate by day keeping topmost occurrence sorted top-to-bottom
        Map<String, OcrWord> uniqueByDay = new LinkedHashMap<>();
        hits.stream()
                .sorted(Comparator.comparingInt(OcrWord::centerY))
                .forEach(w -> uniqueByDay.putIfAbsent(dayMap.get(w), w));

        List<OcrWord> ordered = uniqueByDay.values().stream()
                .sorted(Comparator.comparingInt(OcrWord::centerY))
                .toList();
        if (ordered.size() < 2) {
            return List.of();
        }

        int halfStep = estimateHalfSpan(ordered, false);
        int medianStep = Math.max(50, halfStep * 2);
        List<DayRow> rows = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            OcrWord curr = ordered.get(i);
            String day = dayMap.get(curr);
            int top = i == 0
                    ? Math.max(headerBottom + 2, curr.centerY() - medianStep / 2)
                    : (ordered.get(i - 1).centerY() + curr.centerY()) / 2;
            int bottom = i == ordered.size() - 1
                    ? curr.centerY() + medianStep / 2
                    : (curr.centerY() + ordered.get(i + 1).centerY()) / 2;

            if (gridBounds != null && !gridBounds.rowBoundaries().isEmpty()) {
                top = snapToNearest(top, gridBounds.rowBoundaries(), Math.max(25, medianStep / 3));
                bottom = snapToNearest(bottom, gridBounds.rowBoundaries(), Math.max(25, medianStep / 3));
            }
            if (bottom <= top) {
                bottom = top + medianStep;
            }
            double conf = Math.min(0.98, Math.max(0.5, curr.confidence() / 100.0));
            rows.add(new DayRow(day, curr.centerY(), top, bottom, curr.right(), conf));
        }
        return rows;
    }

    private List<String[]> normalizeMonotonicSchedule(List<String[]> pairs) {
        List<String[]> normalized = new ArrayList<>();
        int prevMinutes = -1;
        for (String[] pair : pairs) {
            int sMin = toMinutes(pair[0]);
            int eMin = toMinutes(pair[1]);
            if (sMin >= 0 && prevMinutes >= 0) {
                if (sMin < prevMinutes && sMin + 12 * 60 >= prevMinutes && sMin + 12 * 60 <= 21 * 60) {
                    sMin += 12 * 60;
                }
            }
            if (sMin >= 0 && eMin >= 0 && eMin <= sMin && eMin + 12 * 60 <= 22 * 60) {
                eMin += 12 * 60;
            }
            String sStr = sMin >= 0 ? String.format(Locale.ROOT, "%02d:%02d", sMin / 60, sMin % 60) : pair[0];
            String eStr = eMin >= 0 ? String.format(Locale.ROOT, "%02d:%02d", eMin / 60, eMin % 60) : pair[1];
            if (eMin > prevMinutes) prevMinutes = eMin;
            normalized.add(new String[]{sStr, eStr});
        }
        return normalized;
    }

    private int toMinutes(String hhmm) {
        try {
            LocalTime t = LocalTime.parse(hhmm, DateTimeFormatter.ofPattern("HH:mm"));
            return t.getHour() * 60 + t.getMinute();
        } catch (Exception e) {
            return -1;
        }
    }

    private int estimateHalfSpan(List<OcrWord> anchors, boolean horizontal) {
        if (anchors.size() < 2) return 150;
        int first = horizontal ? anchors.get(0).centerX() : anchors.get(0).centerY();
        int last = horizontal ? anchors.get(anchors.size() - 1).centerX() : anchors.get(anchors.size() - 1).centerY();
        return Math.max(45, (last - first) / (2 * (anchors.size() - 1)));
    }

    private List<TimeSlotRow> detectTimeSlotRows(
            List<OcrWord> words,
            int headerBottom,
            int firstColLeft,
            GridBounds gridBounds
    ) {
        List<OcrWord> timeCandidates = words.stream()
                .filter(w -> w.top() > headerBottom - 10)
                .filter(w -> w.centerX() < firstColLeft + 40)
                .filter(w -> isTimeAxisToken(w.text()))
                .sorted(Comparator.comparingInt(OcrWord::top).thenComparingInt(OcrWord::left))
                .toList();

        if (timeCandidates.isEmpty()) {
            return List.of();
        }

        List<List<OcrWord>> bands = new ArrayList<>();
        for (OcrWord w : timeCandidates) {
            if (bands.isEmpty()) {
                bands.add(new ArrayList<>(List.of(w)));
                continue;
            }
            List<OcrWord> lastBand = bands.get(bands.size() - 1);
            int lastBottom = lastBand.stream().mapToInt(OcrWord::bottom).max().orElse(0);
            int avgH = (int) lastBand.stream().mapToInt(OcrWord::height).average().orElse(20);
            if (w.top() - lastBottom <= Math.max(18, avgH * 1.4)) {
                lastBand.add(w);
            } else {
                bands.add(new ArrayList<>(List.of(w)));
            }
        }

        List<TimeSlotRow> rawSlots = new ArrayList<>();
        for (List<OcrWord> band : bands) {
            List<List<OcrWord>> bandLines = groupIntoLines(band);
            String joined = bandLines.stream()
                    .map(line -> line.stream().map(OcrWord::text).reduce((a, b) -> a + " " + b).orElse(""))
                    .filter(s -> !s.isBlank())
                    .reduce((a, b) -> a + " " + b)
                    .orElse("");
            String[] range = extractTimeRange(joined);
            if (range == null) continue;
            int minTop = band.stream().mapToInt(OcrWord::top).min().orElse(0);
            int maxBot = band.stream().mapToInt(OcrWord::bottom).max().orElse(0);
            int maxRight = band.stream().mapToInt(OcrWord::right).max().orElse(0);
            int centerY = (minTop + maxBot) / 2;
            double avgConf = band.stream().mapToDouble(OcrWord::confidence).average().orElse(60.0) / 100.0;
            rawSlots.add(new TimeSlotRow(range[0], range[1], centerY, minTop, maxBot, maxRight, Math.min(0.98, Math.max(0.4, avgConf))));
        }

        if (rawSlots.isEmpty()) {
            return List.of();
        }

        rawSlots.sort(Comparator.comparingInt(TimeSlotRow::centerY));
        int medianStep = 140;
        if (rawSlots.size() >= 2) {
            List<Integer> diffs = new ArrayList<>();
            for (int i = 1; i < rawSlots.size(); i++) {
                diffs.add(rawSlots.get(i).centerY() - rawSlots.get(i - 1).centerY());
            }
            diffs.sort(Integer::compareTo);
            medianStep = Math.max(50, diffs.get(diffs.size() / 2));
        }

        List<TimeSlotRow> bounded = new ArrayList<>();
        for (int i = 0; i < rawSlots.size(); i++) {
            TimeSlotRow curr = rawSlots.get(i);
            int top = i == 0
                    ? Math.max(headerBottom + 2, curr.centerY() - medianStep / 2)
                    : (rawSlots.get(i - 1).centerY() + curr.centerY()) / 2;
            int bottom = i == rawSlots.size() - 1
                    ? curr.centerY() + medianStep / 2
                    : (curr.centerY() + rawSlots.get(i + 1).centerY()) / 2;

            if (gridBounds != null && !gridBounds.rowBoundaries().isEmpty()) {
                top = snapToNearest(top, gridBounds.rowBoundaries(), Math.max(25, medianStep / 4));
                bottom = snapToNearest(bottom, gridBounds.rowBoundaries(), Math.max(25, medianStep / 4));
            }
            if (bottom <= top) {
                bottom = top + medianStep;
            }
            bounded.add(new TimeSlotRow(curr.startTime(), curr.endTime(), curr.centerY(), top, bottom, curr.maxRightX(), curr.confidence()));
        }
        return bounded;
    }

    private ExtractedRow buildCellEntry(
            List<OcrWord> cellWords,
            String day,
            double dayConf,
            String startTime,
            String endTime,
            double timeConf,
            List<String> knownFacultyNames,
            HeaderMetadata meta,
            LegendInfo legend
    ) {
        List<List<OcrWord>> lines = groupIntoLines(cellWords);
        List<String> lineTexts = lines.stream()
                .map(l -> l.stream().map(OcrWord::text).reduce((a, b) -> a + " " + b).orElse("").trim())
                .filter(s -> !s.isBlank())
                .toList();
        if (lineTexts.isEmpty()) {
            return null;
        }

        String room = "";
        double roomConf = 0.0;
        String faculty = "";
        double facultyConf = 0.0;
        String className = "";
        double classConf = 0.0;
        String subjectCode = "";

        List<String> subjectLines = new ArrayList<>();
        List<Double> subjectWordConfs = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            List<OcrWord> lineWords = lines.get(i);
            String text = cleanText(lineWords.stream().map(OcrWord::text).reduce((a, b) -> a + " " + b).orElse(""));
            if (text.isBlank()) continue;
            double lineConf = lineWords.stream().mapToDouble(OcrWord::confidence).average().orElse(50.0) / 100.0;

            String matchedKnownFaculty = matchKnownFaculty(text, knownFacultyNames);
            if (faculty.isEmpty() && (matchedKnownFaculty != null || FACULTY_LINE_PATTERN.matcher(text).matches())) {
                faculty = matchedKnownFaculty != null ? matchedKnownFaculty : text.replaceFirst("(?i)^faculty\\s*:\\s*", "").trim();
                facultyConf = Math.min(0.95, Math.max(0.5, lineConf));
                continue;
            }

            // Initials line in middle of a multi-line cell (e.g. SL, NA, MG, VK/CB, AI/SG)
            if (faculty.isEmpty() && i > 0 && lines.size() >= 2 && isLikelyFacultyInitials(text, legend)) {
                String resolved = resolveFacultyInitials(text, legend, knownFacultyNames);
                faculty = resolved != null ? resolved : text;
                facultyConf = resolved != null ? Math.min(0.88, Math.max(0.55, lineConf)) : Math.min(0.68, lineConf);
                continue;
            }

            Matcher classMatcher = CLASS_LINE_PATTERN.matcher(text);
            if (className.isEmpty() && classMatcher.matches() && i == 0 && lines.size() > 1
                    && !SUBJECT_CODE_PATTERN.matcher(text).find()) {
                className = (classMatcher.group(1) != null ? classMatcher.group(1) : classMatcher.group(2)).trim();
                classConf = Math.min(0.95, Math.max(0.5, lineConf));
                continue;
            }

            boolean explicitRoom = EXPLICIT_ROOM_PREFIX_PATTERN.matcher(text).find()
                    || LAB_KEYWORD_PATTERN.matcher(text).find();
            boolean isSubjectCodeLine = SUBJECT_CODE_PATTERN.matcher(text).matches() && !explicitRoom;
            boolean allowRoomMatch = (i > 0 || lines.size() == 1 || explicitRoom) && !isSubjectCodeLine;
            if (room.isEmpty() && allowRoomMatch && ROOM_LINE_PATTERN.matcher(text).find()) {
                room = text;
                roomConf = Math.min(0.95, Math.max(0.5, lineConf));
                continue;
            }

            subjectLines.add(text);
            for (OcrWord w : lineWords) {
                subjectWordConfs.add(Math.max(0.0, Math.min(1.0, w.confidence() / 100.0)));
            }
        }

        String rawSubject = String.join(" ", subjectLines).trim();
        if (rawSubject.isBlank()) {
            return null;
        }

        // Parse slash-delimited cell tokens like "SEPM/CSIT-601/CS-2" or standalone codes like "CSIT-603(A)(B)"
        String subject = rawSubject;
        if (rawSubject.contains("/")) {
            String[] parts = rawSubject.split("\\s*/\\s*");
            List<String> nonMeta = new ArrayList<>();
            for (String p : parts) {
                String t = p.trim();
                if (t.isEmpty()) continue;
                Matcher codeM = SUBJECT_CODE_PATTERN.matcher(t);
                if (subjectCode.isEmpty() && codeM.matches()) {
                    subjectCode = t;
                } else if (className.isEmpty() && t.matches("(?i)[A-Z]{2,4}-\\d{1,2}[A-Z]?")) {
                    className = t;
                    classConf = 0.85;
                } else {
                    nonMeta.add(t);
                }
            }
            if (!nonMeta.isEmpty()) {
                subject = String.join(" / ", nonMeta);
            } else if (!subjectCode.isEmpty() && legend != null) {
                String legendName = lookupLegendSubject(subjectCode, legend);
                if (legendName != null) {
                    subject = legendName;
                }
            }
        } else {
            Matcher codeM = SUBJECT_CODE_PATTERN.matcher(rawSubject);
            if (codeM.find()) {
                subjectCode = codeM.group(1);
                if (legend != null) {
                    String legendName = lookupLegendSubject(subjectCode, legend);
                    if (legendName != null && rawSubject.equalsIgnoreCase(subjectCode)) {
                        subject = legendName;
                    }
                }
            }
        }

        // Fallback to header metadata ONLY if extracted directly from the OCR header (never fabricated)
        if (className.isEmpty() && meta != null && !meta.className().isEmpty()) {
            className = meta.className();
            classConf = 0.72; // Inferred from header, still highlight for confirmation
        }

        double subjectConf = subjectWordConfs.stream().mapToDouble(Double::doubleValue).average().orElse(0.45);
        if (subject.length() < 3) {
            subjectConf = Math.min(subjectConf, 0.55);
        }

        boolean labRequired = LAB_KEYWORD_PATTERN.matcher(subject).find()
                || LAB_KEYWORD_PATTERN.matcher(room).find();
        String sessionType = labRequired ? "LAB" : "LECTURE";

        Map<String, Double> confidence = new LinkedHashMap<>();
        confidence.put("className", round2(classConf));
        confidence.put("subject", round2(subjectConf));
        confidence.put("faculty", round2(facultyConf));
        confidence.put("day", round2(dayConf));
        confidence.put("startTime", round2(timeConf));
        confidence.put("endTime", round2(timeConf));
        confidence.put("room", round2(roomConf));
        confidence.put("labRequired", round2(labRequired ? 0.85 : 0.75));

        List<String> uncertain = confidence.entrySet().stream()
                .filter(e -> e.getValue() < 0.8)
                .map(Map.Entry::getKey)
                .toList();

        return new ExtractedRow(
                meta != null ? meta.academicYear() : "",
                meta != null ? meta.semester() : "",
                className,
                subjectCode,
                subject,
                faculty,
                day,
                startTime,
                endTime,
                room,
                sessionType,
                labRequired,
                confidence,
                uncertain,
                !uncertain.isEmpty()
        );
    }

    private HeaderMetadata extractHeaderMetadata(List<OcrWord> words) {
        String text = TesseractOcrEngine.buildRawText(words);
        String academicYear = "";
        String semester = "";
        String className = "";
        String defaultRoom = "";

        Matcher yearRange = Pattern.compile("\\b(20\\d{2})\\s*[-/]\\s*(20\\d{2})\\b").matcher(text);
        if (yearRange.find()) {
            academicYear = yearRange.group(1) + "-" + yearRange.group(2);
        } else {
            Matcher termMonth = Pattern.compile("(?i)(Jan|Feb|Jun|Jul|Aug|Dec)[a-z\\-]*\\s*(20\\d{2})").matcher(text);
            if (termMonth.find()) {
                int y = Integer.parseInt(termMonth.group(2));
                String m = termMonth.group(1).toLowerCase(Locale.ROOT);
                academicYear = (m.startsWith("jan") || m.startsWith("feb") || m.startsWith("jun"))
                        ? (y - 1) + "-" + y
                        : y + "-" + (y + 1);
            }
        }

        Matcher semM = Pattern.compile("(?i)\\bSem(?:ester)?\\s*[:\\-]?\\s*([IVX]{1,4}|[1-8])\\b").matcher(text);
        if (semM.find()) {
            String tok = semM.group(1).toUpperCase(Locale.ROOT);
            semester = ROMAN_SEMESTERS.getOrDefault(tok, tok);
        }

        Matcher branchM = Pattern.compile("(?i)\\bBranch\\s*[:\\-]?\\s*([A-Z0-9-]{2,15})").matcher(text);
        if (branchM.find()) {
            className = branchM.group(1).trim();
        }

        Matcher roomM = Pattern.compile("(?i)\\bLecture\\s+Room\\s*[:\\-]?\\s*([A-Z0-9-]{2,20})").matcher(text);
        if (roomM.find()) {
            defaultRoom = roomM.group(1).trim();
        }
        return new HeaderMetadata(academicYear, semester, className, defaultRoom);
    }

    private LegendInfo extractLegendInfo(List<OcrWord> words) {
        Map<String, String> subjectByCode = new LinkedHashMap<>();
        Map<String, String> facultyByAbbr = new LinkedHashMap<>();
        int legendStartY = -1;

        List<List<OcrWord>> lines = groupIntoLines(words);
        for (List<OcrWord> line : lines) {
            String text = line.stream().map(OcrWord::text).reduce((a, b) -> a + " " + b).orElse("").trim();
            if (legendStartY < 0 && text.matches("(?i).*\\bSubject\\s+Code\\b.*\\bSubject\\b.*")) {
                legendStartY = line.get(0).top();
                continue;
            }
            if (legendStartY > 0) {
                Matcher codeM = SUBJECT_CODE_PATTERN.matcher(text);
                if (codeM.find()) {
                    String code = codeM.group(1).toUpperCase(Locale.ROOT);
                    String rest = text.substring(codeM.end()).trim();
                    Matcher facM = Pattern.compile("((?:Dr|Prof)\\.?\\s*[A-Za-z.\\s]+?)\\s+([A-Z]{2,4})\\b").matcher(rest);
                    if (facM.find()) {
                        String subjName = rest.substring(0, facM.start()).trim();
                        if (!subjName.isBlank()) subjectByCode.put(code, subjName);
                        facultyByAbbr.put(facM.group(2).toUpperCase(Locale.ROOT), facM.group(1).trim());
                    }
                }
            }
        }
        return new LegendInfo(subjectByCode, facultyByAbbr, legendStartY);
    }

    private String lookupLegendSubject(String code, LegendInfo legend) {
        if (legend == null || code == null) return null;
        String upper = code.toUpperCase(Locale.ROOT);
        String direct = legend.subjectByCode().get(upper);
        if (direct != null) return direct;
        String base = upper.replaceAll("\\([A-Z]\\)", "");
        return legend.subjectByCode().get(base);
    }

    private boolean isLikelyFacultyInitials(String text, LegendInfo legend) {
        if (FACULTY_INITIALS_PATTERN.matcher(text).matches()) {
            return true;
        }
        if (legend != null && !legend.facultyByAbbr().isEmpty()) {
            for (String part : text.split("/")) {
                if (legend.facultyByAbbr().containsKey(part.trim().toUpperCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    private String resolveFacultyInitials(String text, LegendInfo legend, List<String> knownFacultyNames) {
        String firstAbbr = text.split("/")[0].trim().toUpperCase(Locale.ROOT);
        String expanded = legend != null ? legend.facultyByAbbr().get(firstAbbr) : null;
        if (expanded != null) {
            String known = matchKnownFaculty(expanded, knownFacultyNames);
            return known != null ? known : expanded;
        }
        return null;
    }

    private List<List<OcrWord>> groupIntoLines(List<OcrWord> words) {
        List<List<OcrWord>> lines = new ArrayList<>();
        for (OcrWord w : words) {
            boolean placed = false;
            for (List<OcrWord> line : lines) {
                int avgY = (int) line.stream().mapToInt(OcrWord::centerY).average().orElse(w.centerY());
                int avgH = (int) line.stream().mapToInt(OcrWord::height).average().orElse(w.height());
                if (Math.abs(w.centerY() - avgY) <= Math.max(10, avgH * 0.65)) {
                    line.add(w);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                lines.add(new ArrayList<>(List.of(w)));
            }
        }
        for (List<OcrWord> line : lines) {
            line.sort(Comparator.comparingInt(OcrWord::left));
        }
        lines.sort(Comparator.comparingInt(l -> l.get(0).top()));
        return lines;
    }

    public List<ExtractedRow> parseDelimitedLines(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<ExtractedRow> rows = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String clean = line.trim();
            if (clean.isEmpty() || clean.startsWith("```")) continue;
            String delimiterRegex = (clean.contains("|") || clean.contains(";") || clean.contains("\t"))
                    ? "\\s*[|;\\t]\\s*"
                    : "\\s*,\\s*";
            String[] c = clean.split(delimiterRegex, -1);
            if (c.length < 7) continue;
            String headerCheck = String.join(" ", c).toLowerCase(Locale.ROOT);
            if (headerCheck.matches(".*\\b(class|subject|faculty|day|start|end|room)\\b.*")
                    && (c[0].toLowerCase(Locale.ROOT).contains("class") || c[1].toLowerCase(Locale.ROOT).contains("subject"))) {
                continue;
            }
            String day = matchDayToken(c[3]);
            if (day == null) day = "";
            String start = parseSingleTime(c[4]);
            String end = parseSingleTime(c[5]);
            String room = c[6].trim();
            boolean lab = (c.length > 7 && LAB_KEYWORD_PATTERN.matcher(c[7]).find())
                    || (c.length > 7 && c[7].toLowerCase(Locale.ROOT).matches(".*\\b(yes|true)\\b.*"))
                    || LAB_KEYWORD_PATTERN.matcher(c[1]).find()
                    || LAB_KEYWORD_PATTERN.matcher(room).find();

            Map<String, Double> confidence = new LinkedHashMap<>();
            confidence.put("className", c[0].isBlank() ? 0.0 : 0.65);
            confidence.put("subject", c[1].isBlank() ? 0.0 : 0.75);
            confidence.put("faculty", c[2].isBlank() ? 0.0 : 0.65);
            confidence.put("day", day.isEmpty() ? 0.0 : 0.95);
            confidence.put("startTime", start.isEmpty() ? 0.0 : 0.95);
            confidence.put("endTime", end.isEmpty() ? 0.0 : 0.95);
            confidence.put("room", room.isBlank() ? 0.0 : 0.75);
            confidence.put("labRequired", c.length > 7 ? 0.85 : 0.6);

            List<String> uncertain = confidence.entrySet().stream()
                    .filter(e -> e.getValue() < 0.8)
                    .map(Map.Entry::getKey)
                    .toList();
            rows.add(new ExtractedRow(
                    "", "", c[0].trim(), "", c[1].trim(), c[2].trim(), day, start, end, room,
                    lab ? "LAB" : "LECTURE", lab,
                    confidence, uncertain, !uncertain.isEmpty()
            ));
        }
        return rows;
    }

    static String matchDayToken(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        if (clean.length() < 3) return null;
        String direct = DAY_ALIASES.get(clean);
        if (direct != null) return direct;
        String normalized = clean.replace('0', 'O').replace('1', 'I').replace('5', 'S');
        direct = DAY_ALIASES.get(normalized);
        if (direct != null) return direct;
        for (String full : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")) {
            if (normalized.length() >= 5 && editDistance(normalized, full) <= 2) {
                return full;
            }
        }
        return null;
    }

    static String[] extractTimeRange(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String normalized = normalizeTimeOcrNoise(raw);
        Matcher m = TIME_RANGE_PATTERN.matcher(normalized);
        if (m.find()) {
            String start = parseSingleTime(m.group(1));
            String end = parseSingleTime(m.group(2));
            if (!start.isEmpty() && !end.isEmpty()) {
                return new String[]{start, end};
            }
        }
        Matcher single = Pattern.compile("(\\d{1,2}[:.;]\\d{2}(?:\\s*[AP]M)?)").matcher(normalized);
        List<String> times = new ArrayList<>();
        while (single.find()) {
            String parsed = parseSingleTime(single.group(1));
            if (!parsed.isEmpty()) times.add(parsed);
        }
        if (times.size() >= 2) {
            return new String[]{times.get(0), times.get(1)};
        }
        return null;
    }

    static String parseSingleTime(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String norm = normalizeTimeOcrNoise(raw).replace('.', ':').replace(';', ':').replaceAll("\\s+", " ").trim();
        for (String pattern : List.of("H:mm", "HH:mm", "HH:mm:ss", "H:mm:ss", "h:mm a", "hh:mm a", "h:mma", "hh:mma")) {
            try {
                LocalTime parsed = LocalTime.parse(norm, DateTimeFormatter.ofPattern(pattern, Locale.ROOT));
                return parsed.format(DateTimeFormatter.ofPattern("HH:mm"));
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    private static String normalizeTimeOcrNoise(String raw) {
        return raw.toUpperCase(Locale.ROOT)
                .replaceAll("(?<=\\d)[O](?=\\d|:)|(?<=:)[O](?=\\d)|(?<=\\b)[O](?=:\\d{2})", "0")
                .replaceAll("(?<=\\d)[Il](?=\\d|:)|(?<=:)[Il](?=\\d)|\\bi(?=[21][:.;]\\d{2})", "1")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String matchKnownFaculty(String text, List<String> knownFacultyNames) {
        if (knownFacultyNames == null || knownFacultyNames.isEmpty()) return null;
        String lower = text.toLowerCase(Locale.ROOT).replace(".", "").replaceAll("\\s+", " ").trim();
        for (String name : knownFacultyNames) {
            if (name == null || name.isBlank()) continue;
            String normalizedKnown = name.toLowerCase(Locale.ROOT).replace(".", "").replaceAll("\\s+", " ").trim();
            if (lower.equals(normalizedKnown) || lower.contains(normalizedKnown) || normalizedKnown.contains(lower) && lower.length() >= 5) {
                return name.trim();
            }
        }
        return null;
    }

    private boolean isTimeRangeToken(String raw) {
        return extractTimeRange(raw) != null;
    }

    private boolean isTimeAxisToken(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String norm = normalizeTimeOcrNoise(raw);
        return norm.matches(".*\\d.*")
                || norm.equals("AM")
                || norm.equals("PM")
                || norm.equals("-")
                || norm.equals("–")
                || norm.equals("—")
                || norm.equals("TO");
    }

    private boolean isNoiseToken(String text) {
        String trimmed = text.trim();
        return trimmed.isEmpty() || trimmed.matches("^[|_~=\\-.,:;]+$");
    }

    private String cleanText(String s) {
        return s.replaceAll("[|_~]+", " ").replaceAll("\\s+", " ").trim();
    }

    private int snapToNearest(int value, List<Integer> candidates, int maxDist) {
        int best = value;
        int bestDist = maxDist + 1;
        for (int c : candidates) {
            int d = Math.abs(c - value);
            if (d < bestDist) {
                bestDist = d;
                best = c;
            }
        }
        return best;
    }

    private static int editDistance(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost);
            }
        }
        return dp[a.length()][b.length()];
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}

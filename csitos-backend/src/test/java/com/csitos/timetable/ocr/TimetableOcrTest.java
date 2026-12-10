package com.csitos.timetable.ocr;

import static org.junit.jupiter.api.Assertions.*;

import com.csitos.timetable.ocr.TesseractOcrEngine.OcrWord;
import com.csitos.timetable.ocr.TimetableImagePreprocessor.PreprocessedImage;
import com.csitos.timetable.ocr.TimetableStructureExtractor.ExtractedRow;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

class TimetableOcrTest {

    private final TimetableImagePreprocessor preprocessor = new TimetableImagePreprocessor();
    private final TimetableStructureExtractor extractor = new TimetableStructureExtractor();

    @Test
    void rejectsEmptyOrUnreadableImageWithMeaningfulError() {
        OcrProcessingException emptyEx = assertThrows(
                OcrProcessingException.class,
                () -> preprocessor.preprocess(new byte[0])
        );
        assertEquals(HttpStatus.BAD_REQUEST, emptyEx.getStatus());

        OcrProcessingException corruptEx = assertThrows(
                OcrProcessingException.class,
                () -> preprocessor.preprocess(new byte[]{1, 2, 3, 4, 5})
        );
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, corruptEx.getStatus());
        assertTrue(corruptEx.getMessage().toLowerCase().contains("image"));
    }

    @Test
    void throwsMeaningfulErrorWhenTesseractOrTessdataIsMissing(@TempDir Path tempDir) throws Exception {
        TesseractOcrEngine missingExe = new TesseractOcrEngine(
                tempDir.resolve("nonexistent-tesseract.exe").toString(),
                "",
                "eng",
                (cmd, env) -> new TesseractOcrEngine.ProcessResult(0, "", "")
        );
        OcrProcessingException exeEx = assertThrows(
                OcrProcessingException.class,
                missingExe::resolveAndValidateEngine
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exeEx.getStatus());
        assertTrue(exeEx.getMessage().contains("TESSERACT_PATH"));

        Path fakeExe = Files.createFile(tempDir.resolve("tesseract.exe"));
        Path emptyTessdata = Files.createDirectory(tempDir.resolve("tessdata"));
        TesseractOcrEngine missingLang = new TesseractOcrEngine(
                fakeExe.toString(),
                emptyTessdata.toString(),
                "eng",
                (cmd, env) -> new TesseractOcrEngine.ProcessResult(0, "", "")
        );
        OcrProcessingException langEx = assertThrows(
                OcrProcessingException.class,
                missingLang::resolveAndValidateEngine
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, langEx.getStatus());
        assertTrue(langEx.getMessage().contains("eng.traineddata"));
    }

    @Test
    void throwsMeaningfulErrorWhenTesseractExecutionFails(@TempDir Path tempDir) throws Exception {
        Path fakeExe = Files.createFile(tempDir.resolve("tesseract.exe"));
        Path tessdata = Files.createDirectory(tempDir.resolve("tessdata"));
        Files.createFile(tessdata.resolve("eng.traineddata"));

        TesseractOcrEngine failingEngine = new TesseractOcrEngine(
                fakeExe.toString(),
                tessdata.toString(),
                "eng",
                (cmd, env) -> new TesseractOcrEngine.ProcessResult(1, "", "Error opening data file")
        );
        byte[] samplePng = renderSampleTimetablePng();
        PreprocessedImage pre = preprocessor.preprocess(samplePng);
        OcrProcessingException execEx = assertThrows(
                OcrProcessingException.class,
                () -> failingEngine.extractTsv(pre.pngBytes())
        );
        assertEquals(HttpStatus.BAD_GATEWAY, execEx.getStatus());
        assertTrue(execEx.getMessage().contains("Error opening data file"));
    }

    @Test
    void extractsStructuredRowsWithCorrectDayTimeSubjectAndReviewFlagsFromTsv() {
        List<OcrWord> words = List.of(
                // Headers
                new OcrWord(1, 1, 1, 300, 40, 140, 32, 95.0, "Monday"),
                new OcrWord(1, 1, 1, 620, 40, 140, 32, 93.0, "Tuesday"),
                // Row 1 time slot
                new OcrWord(1, 2, 1, 40, 150, 70, 26, 92.0, "8:00"),
                new OcrWord(1, 2, 1, 118, 150, 45, 26, 91.0, "AM"),
                new OcrWord(1, 2, 1, 170, 150, 14, 26, 90.0, "-"),
                new OcrWord(1, 2, 2, 40, 182, 85, 26, 92.0, "10:00"),
                new OcrWord(1, 2, 2, 132, 182, 45, 26, 91.0, "AM"),
                // Monday 8-10 cell: Mathematics / Room 301
                new OcrWord(1, 3, 1, 290, 148, 170, 28, 94.0, "Mathematics"),
                new OcrWord(1, 3, 2, 300, 185, 70, 24, 92.0, "Room"),
                new OcrWord(1, 3, 2, 378, 185, 50, 24, 91.0, "301"),
                // Tuesday 8-10 cell: low-confidence lab + faculty
                new OcrWord(1, 4, 1, 610, 148, 110, 28, 62.0, "Physics"),
                new OcrWord(1, 4, 1, 728, 148, 65, 28, 64.0, "Lab"),
                new OcrWord(1, 4, 2, 615, 185, 55, 24, 88.0, "Sci."),
                new OcrWord(1, 4, 2, 678, 185, 52, 24, 89.0, "Lab"),
                new OcrWord(1, 4, 2, 738, 185, 20, 24, 90.0, "1")
        );

        String rawText = TesseractOcrEngine.buildRawText(words);
        assertTrue(rawText.contains("Monday"));
        assertTrue(rawText.contains("Mathematics"));

        List<ExtractedRow> rows = extractor.extract(words, null, rawText, List.of());
        assertEquals(2, rows.size());

        ExtractedRow mon = rows.get(0);
        assertEquals("MONDAY", mon.day());
        assertEquals("08:00", mon.startTime());
        assertEquals("10:00", mon.endTime());
        assertEquals("Mathematics", mon.subject());
        assertEquals("Room 301", mon.room());
        assertEquals("", mon.faculty()); // Not invented when absent
        assertEquals("", mon.className()); // Not invented when absent
        assertFalse(mon.labRequired());
        assertTrue(mon.needsReview());
        assertTrue(mon.uncertainFields().contains("faculty"));

        ExtractedRow tue = rows.get(1);
        assertEquals("TUESDAY", tue.day());
        assertEquals("08:00", tue.startTime());
        assertEquals("10:00", tue.endTime());
        assertEquals("Physics Lab", tue.subject());
        assertEquals("Sci. Lab 1", tue.room());
        assertTrue(tue.labRequired());
        assertTrue(tue.needsReview());
        assertTrue(tue.uncertainFields().contains("subject"));
    }

    @Test
    void returnsNoStructuredRowsWhenOcrTextContainsNoTimetableStructure() {
        List<OcrWord> nonTimetableWords = List.of(
                new OcrWord(1, 1, 1, 50, 50, 120, 30, 95.0, "Welcome"),
                new OcrWord(1, 1, 1, 180, 50, 90, 30, 95.0, "back"),
                new OcrWord(1, 2, 1, 50, 110, 150, 25, 92.0, "CSITOS"),
                new OcrWord(1, 2, 1, 210, 110, 150, 25, 92.0, "Portal")
        );
        String rawText = TesseractOcrEngine.buildRawText(nonTimetableWords);
        List<ExtractedRow> rows = extractor.extract(nonTimetableWords, null, rawText, List.of());
        assertTrue(rows.isEmpty());
    }

    @Test
    void endToEndRealTesseractOcrExtractsRenderedTimetableImageWhenEngineIsInstalled() throws Exception {
        TesseractOcrEngine engine = new TesseractOcrEngine("tesseract", "", "eng");
        try {
            engine.resolveAndValidateEngine();
        } catch (OcrProcessingException notInstalled) {
            return; // Environment without installed tesseract binary skips binary execution test
        }

        byte[] png = renderSampleTimetablePng();
        PreprocessedImage pre = preprocessor.preprocess(png);
        TesseractOcrEngine.OcrResult ocr = engine.extractTsv(pre.pngBytes());
        assertFalse(ocr.rawText().isBlank(), "Expected raw OCR text from rendered timetable PNG");

        List<ExtractedRow> rows = extractor.extract(ocr.words(), pre.gridBounds(), ocr.rawText(), List.of("Dr. Amit Sharma"));
        assertFalse(rows.isEmpty(), "Expected structured rows from rendered timetable PNG; rawText=" + ocr.rawText());
        assertTrue(rows.stream().anyMatch(r -> r.day().equals("MONDAY") && r.subject().toLowerCase().contains("mathematics")));
        assertTrue(rows.stream().anyMatch(r -> r.day().equals("TUESDAY") && r.subject().toLowerCase().contains("physics")));
    }

    @Test
    void extractsSmallTextFromWhatsAppStyleScreenshotWithBlackMargins() throws Exception {
        TesseractOcrEngine engine = new TesseractOcrEngine("tesseract", "", "eng");
        try {
            engine.resolveAndValidateEngine();
        } catch (OcrProcessingException notInstalled) {
            return;
        }

        // Simulate a narrow/tall WhatsApp phone screenshot with large black top/bottom margins and small table text
        BufferedImage img = new BufferedImage(600, 900, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, 600, 900);
        g.setColor(Color.WHITE);
        g.fillRect(20, 280, 560, 240);
        g.setColor(Color.DARK_GRAY);
        g.drawRect(30, 290, 540, 220);
        g.drawLine(170, 290, 170, 510);
        g.drawLine(370, 290, 370, 510);
        g.drawLine(30, 345, 570, 345);
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString("Monday", 230, 325);
        g.drawString("Tuesday", 430, 325);
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.drawString("09:00 AM - 10:00 AM", 38, 415);
        g.drawString("Algorithms", 215, 405);
        g.drawString("Room 204", 215, 430);
        g.drawString("Networks Lab", 415, 405);
        g.drawString("Lab 340", 415, 430);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", out);

        PreprocessedImage pre = preprocessor.preprocess(out.toByteArray());
        assertTrue(pre.stepsApplied().stream().anyMatch(s -> s.startsWith("margins-cropped")),
                "Expected WhatsApp black margins to be cropped: " + pre.stepsApplied());
        TesseractOcrEngine.OcrResult ocr = engine.extractTsv(pre.pngBytes());
        assertFalse(ocr.rawText().isBlank(), "Expected raw OCR text after margin crop & upscaling");

        List<ExtractedRow> rows = extractor.extract(ocr.words(), pre.gridBounds(), ocr.rawText(), List.of());
        assertFalse(rows.isEmpty(), "Expected structured rows from WhatsApp screenshot; rawText=" + ocr.rawText());
        assertTrue(rows.stream().anyMatch(r -> r.day().equals("MONDAY") && r.subject().toLowerCase().contains("algorithm")));
        assertTrue(rows.stream().anyMatch(r -> r.day().equals("TUESDAY") && r.labRequired()));
    }

    static byte[] renderSampleTimetablePng() throws Exception {
        BufferedImage img = new BufferedImage(1000, 420, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 1000, 420);

        g.setColor(Color.DARK_GRAY);
        g.drawRect(20, 20, 940, 360);
        g.drawLine(250, 20, 250, 380);
        g.drawLine(600, 20, 600, 380);
        g.drawLine(20, 100, 960, 100);
        g.drawLine(20, 240, 960, 240);

        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 28));
        g.drawString("Monday", 360, 72);
        g.drawString("Tuesday", 710, 72);

        g.setFont(new Font("SansSerif", Font.PLAIN, 22));
        g.drawString("08:00 AM - 10:00 AM", 32, 175);
        g.drawString("Mathematics", 320, 155);
        g.drawString("Room 301", 320, 195);
        g.drawString("Physics Lab", 680, 155);
        g.drawString("Sci. Lab 1", 680, 195);

        g.drawString("10:00 AM - 12:00 PM", 32, 315);
        g.drawString("Data Structures", 320, 295);
        g.drawString("Dr. Amit Sharma", 320, 335);

        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void extractsTransposedMatrixTimetableWithTimeColumnsAndDayRows() {
        List<OcrWord> words = List.of(
                // Header metadata
                new OcrWord(1, 1, 1, 80, 15, 110, 22, 92.0, "Branch:"),
                new OcrWord(1, 1, 1, 200, 15, 65, 22, 92.0, "CS-2"),
                new OcrWord(1, 1, 1, 400, 15, 65, 22, 92.0, "Sem:"),
                new OcrWord(1, 1, 1, 475, 15, 30, 22, 92.0, "VI"),
                // Time slot columns
                new OcrWord(1, 2, 1, 220, 60, 130, 24, 94.0, "10:30-11:20"),
                new OcrWord(1, 2, 1, 460, 60, 130, 24, 93.0, "01:00-1:50"),
                new OcrWord(1, 2, 1, 700, 60, 130, 24, 94.0, "01:50-02:40"),
                // Day rows on left axis
                new OcrWord(1, 3, 1, 30, 140, 70, 24, 95.0, "MON"),
                new OcrWord(1, 4, 1, 30, 260, 70, 24, 95.0, "TUE"),
                // MON col 1: SEPM/CSIT-601/CS-2 / SL / Lab-337
                new OcrWord(1, 5, 1, 210, 130, 180, 22, 91.0, "SEPM/CSIT-601/CS-2"),
                new OcrWord(1, 5, 2, 260, 160, 35, 20, 88.0, "SL"),
                new OcrWord(1, 5, 3, 240, 188, 90, 20, 90.0, "Lab-337"),
                // MON col 2: LUNCH break should be skipped
                new OcrWord(1, 6, 1, 485, 160, 80, 24, 92.0, "LUNCH"),
                // TUE col 3: CSIT-602 / NA / LR-336
                new OcrWord(1, 7, 1, 710, 250, 110, 22, 93.0, "CSIT-602"),
                new OcrWord(1, 7, 2, 740, 280, 35, 20, 86.0, "NA"),
                new OcrWord(1, 7, 3, 725, 308, 80, 20, 91.0, "LR-336")
        );

        String rawText = TesseractOcrEngine.buildRawText(words);
        List<ExtractedRow> rows = extractor.extract(words, null, rawText, List.of());
        assertEquals(2, rows.size());

        ExtractedRow mon = rows.get(0);
        assertEquals("MONDAY", mon.day());
        assertEquals("10:30", mon.startTime());
        assertEquals("11:20", mon.endTime());
        assertEquals("CS-2", mon.className());
        assertEquals("CSIT-601", mon.subjectCode());
        assertEquals("SEPM", mon.subject());
        assertEquals("Lab-337", mon.room());
        assertEquals("LAB", mon.sessionType());
        assertTrue(mon.labRequired());

        ExtractedRow tue = rows.get(1);
        assertEquals("TUESDAY", tue.day());
        assertEquals("13:50", tue.startTime());
        assertEquals("14:40", tue.endTime());
        assertEquals("6", tue.semester());
        assertEquals("CSIT-602", tue.subjectCode());
        assertEquals("LR-336", tue.room());
        assertEquals("LECTURE", tue.sessionType());
        assertFalse(tue.labRequired());
    }
}

package com.csitos.timetable.ocr;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TesseractOcrEngine {

    public record OcrWord(
            int blockNum,
            int parNum,
            int lineNum,
            int left,
            int top,
            int width,
            int height,
            double confidence,
            String text
    ) {
        public int centerX() { return left + width / 2; }
        public int centerY() { return top + height / 2; }
        public int right() { return left + width; }
        public int bottom() { return top + height; }
    }

    public record OcrResult(
            String rawText,
            List<OcrWord> words,
            String tesseractExecutable,
            String tessdataDir
    ) {}

    public record ResolvedEngine(Path executable, Path tessdataDir) {}

    @FunctionalInterface
    public interface CommandRunner {
        ProcessResult run(List<String> command, Map<String, String> env) throws IOException, InterruptedException;
    }

    public record ProcessResult(int exitCode, String stdout, String stderr) {}

    private final String configuredExecutable;
    private final String configuredTessdataDir;
    private final String language;
    private final CommandRunner commandRunner;

    @Autowired
    public TesseractOcrEngine(
            @Value("${app.ocr.tesseract-path:tesseract}") String configuredExecutable,
            @Value("${app.ocr.tessdata-dir:}") String configuredTessdataDir,
            @Value("${app.ocr.language:eng}") String language
    ) {
        this(configuredExecutable, configuredTessdataDir, language, TesseractOcrEngine::defaultRun);
    }

    public TesseractOcrEngine(
            String configuredExecutable,
            String configuredTessdataDir,
            String language,
            CommandRunner commandRunner
    ) {
        this.configuredExecutable = configuredExecutable == null ? "" : configuredExecutable.trim();
        this.configuredTessdataDir = configuredTessdataDir == null ? "" : configuredTessdataDir.trim();
        this.language = (language == null || language.isBlank()) ? "eng" : language.trim();
        this.commandRunner = commandRunner;
    }

    public OcrResult extractTsv(byte[] pngBytes) {
        if (pngBytes == null || pngBytes.length == 0) {
            throw new OcrProcessingException(HttpStatus.BAD_REQUEST, "Preprocessed image bytes are empty.");
        }

        ResolvedEngine engine = resolveAndValidateEngine();
        File tempImg;
        try {
            tempImg = File.createTempFile("csitos-ocr-", ".png");
        } catch (IOException ex) {
            throw new OcrProcessingException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not create temporary file for OCR.", ex);
        }

        try {
            try (FileOutputStream fos = new FileOutputStream(tempImg)) {
                fos.write(pngBytes);
            }

            List<OcrWord> words = runTesseractTsv(engine, tempImg, "6");
            if (words.size() < 6) {
                // Sparse/poster tables sometimes segment better with PSM 3 or PSM 11
                List<OcrWord> autoWords = runTesseractTsv(engine, tempImg, "3");
                if (autoWords.size() > words.size()) {
                    words = autoWords;
                }
            }
            if (words.size() < 6) {
                List<OcrWord> sparseWords = runTesseractTsv(engine, tempImg, "11");
                if (sparseWords.size() > words.size()) {
                    words = sparseWords;
                }
            }

            String rawText = buildRawText(words);
            return new OcrResult(rawText, words, engine.executable().toString(), engine.tessdataDir().toString());
        } catch (IOException ex) {
            throw new OcrProcessingException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Failed to invoke Tesseract OCR executable (" + engine.executable() + "): " + ex.getMessage(),
                    ex
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OcrProcessingException(HttpStatus.INTERNAL_SERVER_ERROR, "Tesseract OCR execution was interrupted.", ex);
        } finally {
            tempImg.delete();
        }
    }

    public ResolvedEngine resolveAndValidateEngine() {
        Path exe = findTesseractExecutable();
        if (exe == null) {
            throw new OcrProcessingException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Tesseract OCR executable not found. Configure TESSERACT_PATH (or app.ocr.tesseract-path) "
                            + "to point to tesseract.exe (currently configured: '"
                            + (configuredExecutable.isBlank() ? "tesseract" : configuredExecutable) + "')."
            );
        }

        Path tessdata = findTessdataDirectory(exe);
        if (tessdata == null) {
            throw new OcrProcessingException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Tesseract language data directory (tessdata) containing '" + language
                            + ".traineddata' was not found. Configure TESSDATA_PREFIX or app.ocr.tessdata-dir."
            );
        }

        return new ResolvedEngine(exe, tessdata);
    }

    private List<OcrWord> runTesseractTsv(ResolvedEngine engine, File imageFile, String psm)
            throws IOException, InterruptedException {
        List<String> cmd = List.of(
                engine.executable().toString(),
                imageFile.getAbsolutePath(),
                "stdout",
                "--tessdata-dir", engine.tessdataDir().toString(),
                "-l", language,
                "--psm", psm,
                "--dpi", "300",
                "-c", "tessedit_create_tsv=1"
        );
        Map<String, String> env = Map.of("TESSDATA_PREFIX", engine.tessdataDir().toString());
        ProcessResult result = commandRunner.run(cmd, env);
        if (result.exitCode() != 0) {
            String err = result.stderr() == null || result.stderr().isBlank()
                    ? result.stdout()
                    : result.stderr();
            throw new OcrProcessingException(
                    HttpStatus.BAD_GATEWAY,
                    "Tesseract OCR failed with exit code " + result.exitCode()
                            + (err == null || err.isBlank() ? "" : ": " + err.trim())
            );
        }
        return parseTsv(result.stdout());
    }

    static List<OcrWord> parseTsv(String tsv) {
        if (tsv == null || tsv.isBlank()) {
            return List.of();
        }
        List<OcrWord> words = new ArrayList<>();
        String[] lines = tsv.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank() || (i == 0 && line.startsWith("level\t"))) {
                continue;
            }
            String[] cols = line.split("\t", -1);
            if (cols.length < 12) continue;
            try {
                int level = Integer.parseInt(cols[0].trim());
                if (level != 5) continue;
                int blockNum = Integer.parseInt(cols[2].trim());
                int parNum = Integer.parseInt(cols[3].trim());
                int lineNum = Integer.parseInt(cols[4].trim());
                int left = Integer.parseInt(cols[6].trim());
                int top = Integer.parseInt(cols[7].trim());
                int width = Integer.parseInt(cols[8].trim());
                int height = Integer.parseInt(cols[9].trim());
                double conf = Double.parseDouble(cols[10].trim());
                String text = cols[11].trim();
                if (text.isEmpty() || conf < 0) continue;
                words.add(new OcrWord(blockNum, parNum, lineNum, left, top, width, height, conf, text));
            } catch (NumberFormatException ignored) {
                // Skip malformed TSV row
            }
        }
        return words;
    }

    static String buildRawText(List<OcrWord> words) {
        if (words == null || words.isEmpty()) {
            return "";
        }
        Map<String, List<OcrWord>> grouped = new LinkedHashMap<>();
        List<OcrWord> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparingInt(OcrWord::blockNum)
                .thenComparingInt(OcrWord::parNum)
                .thenComparingInt(OcrWord::lineNum)
                .thenComparingInt(OcrWord::left));
        for (OcrWord w : sorted) {
            String key = w.blockNum() + ":" + w.parNum() + ":" + w.lineNum();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(w);
        }
        StringBuilder sb = new StringBuilder();
        for (List<OcrWord> lineWords : grouped.values()) {
            if (!sb.isEmpty()) sb.append('\n');
            for (int i = 0; i < lineWords.size(); i++) {
                if (i > 0) sb.append(' ');
                sb.append(lineWords.get(i).text());
            }
        }
        return sb.toString().trim();
    }

    private Path findTesseractExecutable() {
        List<String> candidates = new ArrayList<>();
        if (!configuredExecutable.isBlank()) {
            candidates.add(configuredExecutable);
        }
        String envPath = System.getenv("TESSERACT_PATH");
        if (envPath != null && !envPath.isBlank()) {
            candidates.add(envPath.trim());
        }
        if (configuredExecutable.isBlank() || configuredExecutable.equalsIgnoreCase("tesseract")) {
            candidates.add("C:\\Program Files\\Tesseract-OCR\\tesseract.exe");
            candidates.add("C:\\Program Files (x86)\\Tesseract-OCR\\tesseract.exe");
            String localApp = System.getenv("LOCALAPPDATA");
            if (localApp != null && !localApp.isBlank()) {
                candidates.add(localApp + "\\Programs\\Tesseract-OCR\\tesseract.exe");
            }
            candidates.add("C:\\tools\\Tesseract-OCR\\tesseract.exe");
            candidates.add("/usr/bin/tesseract");
            candidates.add("/usr/local/bin/tesseract");
        }

        for (String candidate : candidates) {
            Path direct = resolveExecutableCandidate(candidate);
            if (direct != null) {
                return direct;
            }
        }
        return null;
    }

    private Path resolveExecutableCandidate(String candidate) {
        if (candidate == null || candidate.isBlank()) return null;
        if (candidate.contains("/") || candidate.contains("\\")) {
            Path p = Paths.get(candidate);
            return Files.isRegularFile(p) ? p.toAbsolutePath() : null;
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null || pathEnv.isBlank()) return null;
        for (String dir : pathEnv.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            if (dir.isBlank()) continue;
            for (String name : List.of(candidate, candidate + ".exe")) {
                Path p = Paths.get(dir.trim(), name);
                if (Files.isRegularFile(p)) {
                    return p.toAbsolutePath();
                }
            }
        }
        return null;
    }

    private Path findTessdataDirectory(Path executable) {
        List<Path> candidates = new ArrayList<>();
        if (!configuredTessdataDir.isBlank()) {
            candidates.add(Paths.get(configuredTessdataDir));
        } else {
            String envTessdata = System.getenv("TESSDATA_PREFIX");
            if (envTessdata != null && !envTessdata.isBlank()) {
                candidates.add(Paths.get(envTessdata.trim()));
            }
            if (executable != null && executable.getParent() != null) {
                candidates.add(executable.getParent().resolve("tessdata"));
                if (executable.getParent().getParent() != null) {
                    candidates.add(executable.getParent().getParent().resolve("share").resolve("tessdata"));
                }
            }
            String localApp = System.getenv("LOCALAPPDATA");
            if (localApp != null && !localApp.isBlank()) {
                candidates.add(Paths.get(localApp, "Programs", "Tesseract-OCR", "tessdata"));
            }
            candidates.add(Paths.get("C:\\Program Files\\Tesseract-OCR\\tessdata"));
            candidates.add(Paths.get("C:\\Program Files (x86)\\Tesseract-OCR\\tessdata"));
            candidates.add(Paths.get("/usr/share/tesseract-ocr/5/tessdata"));
            candidates.add(Paths.get("/usr/share/tesseract-ocr/4.00/tessdata"));
            candidates.add(Paths.get("/usr/share/tessdata"));
        }

        String trainedFile = language + ".traineddata";
        for (Path dir : candidates) {
            if (dir != null && Files.isDirectory(dir) && Files.isRegularFile(dir.resolve(trainedFile))) {
                return dir.toAbsolutePath();
            }
        }
        return null;
    }

    private static ProcessResult defaultRun(List<String> command, Map<String, String> extraEnv)
            throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(command);
        if (extraEnv != null) {
            pb.environment().putAll(extraEnv);
        }
        Process p = pb.start();
        byte[] outBytes = p.getInputStream().readNBytes(4_000_000);
        byte[] errBytes = p.getErrorStream().readNBytes(1_000_000);
        int code = p.waitFor();
        return new ProcessResult(
                code,
                new String(outBytes, StandardCharsets.UTF_8),
                new String(errBytes, StandardCharsets.UTF_8)
        );
    }
}

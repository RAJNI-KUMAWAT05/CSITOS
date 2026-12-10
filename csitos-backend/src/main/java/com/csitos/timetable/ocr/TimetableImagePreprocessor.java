package com.csitos.timetable.ocr;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class TimetableImagePreprocessor {

    public record GridBounds(
            int left,
            int top,
            int right,
            int bottom,
            List<Integer> rowBoundaries,
            List<Integer> colBoundaries
    ) {}

    public record PreprocessedImage(
            BufferedImage image,
            byte[] pngBytes,
            GridBounds gridBounds,
            List<String> stepsApplied
    ) {}

    public PreprocessedImage preprocess(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) {
            throw new OcrProcessingException(HttpStatus.BAD_REQUEST, "The selected timetable image is empty.");
        }

        BufferedImage decoded;
        try {
            decoded = ImageIO.read(new ByteArrayInputStream(rawBytes));
        } catch (IOException ex) {
            throw new OcrProcessingException(HttpStatus.UNPROCESSABLE_ENTITY, "Could not decode the uploaded image file.", ex);
        }
        if (decoded == null || decoded.getWidth() < 8 || decoded.getHeight() < 8) {
            throw new OcrProcessingException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "The uploaded file could not be read as a valid timetable image."
            );
        }

        List<String> steps = new ArrayList<>();
        BufferedImage current = toRgb(decoded);

        int orientation = readJpegExifOrientation(rawBytes);
        if (orientation > 1) {
            current = applyExifOrientation(current, orientation);
            steps.add("orientation-corrected(" + orientation + ")");
        }

        BufferedImage cropped = cropUniformMargins(current);
        if (cropped != null) {
            current = cropped;
            steps.add("margins-cropped(" + current.getWidth() + "x" + current.getHeight() + ")");
        }

        // Upscale small images before geometric rectification so edge/grid detection has fine resolution
        int minDim = Math.min(current.getWidth(), current.getHeight());
        if (current.getWidth() < 1600 || minDim < 1200) {
            double scale = Math.min(2200.0 / current.getWidth(), 3200.0 / Math.max(current.getWidth(), current.getHeight()));
            if (scale < 1.3 && minDim < 1000) {
                scale = Math.min(2200.0 / minDim, 3200.0 / Math.max(current.getWidth(), current.getHeight()));
            }
            if (scale > 1.05) {
                int newW = Math.max(1, (int) Math.round(current.getWidth() * scale));
                int newH = Math.max(1, (int) Math.round(current.getHeight() * scale));
                current = resizeBicubic(current, newW, newH);
                steps.add("upscaled(" + newW + "x" + newH + ")");
            }
        }

        BufferedImage rectified = tryPerspectiveRectify(current);
        if (rectified != null) {
            current = rectified;
            steps.add("perspective-rectified");
        } else {
            double skewDeg = estimateSkewAngle(current);
            if (Math.abs(skewDeg) >= 0.5) {
                current = rotateImage(current, -skewDeg);
                steps.add(String.format(java.util.Locale.ROOT, "deskewed(%.1fdeg)", skewDeg));
            }
        }

        BufferedImage gray = toEnhancedGrayscale(current);
        steps.add("grayscale-contrast");

        BufferedImage denoised = denoise3x3(gray);
        steps.add("denoised");

        GridBounds grid = detectGridBoundaries(denoised);
        if (!grid.rowBoundaries().isEmpty() || !grid.colBoundaries().isEmpty()) {
            steps.add("grid-detected(" + grid.rowBoundaries().size() + "x" + grid.colBoundaries().size() + ")");
        }
        BufferedImage ocrReady = eraseLongGridLines(denoised);
        steps.add("grid-lines-cleaned");

        byte[] pngBytes;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(ocrReady, "png", out);
            pngBytes = out.toByteArray();
        } catch (IOException ex) {
            throw new OcrProcessingException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to encode preprocessed image for OCR.", ex);
        }

        return new PreprocessedImage(ocrReady, pngBytes, grid, List.copyOf(steps));
    }

    /**
     * Trims dark WhatsApp screenshot bars or uniform solid outer margins before upscaling
     * so small timetable text inside receives full upscaling resolution.
     */
    private BufferedImage cropUniformMargins(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w < 40 || h < 40) return null;

        int top = 0;
        while (top < h / 2 && isUniformMarginRow(src, top)) top++;
        int bottom = h - 1;
        while (bottom > top + h / 4 && isUniformMarginRow(src, bottom)) bottom--;
        int left = 0;
        while (left < w / 2 && isUniformMarginCol(src, left, top, bottom)) left++;
        int right = w - 1;
        while (right > left + w / 4 && isUniformMarginCol(src, right, top, bottom)) right--;

        int newW = right - left + 1;
        int newH = bottom - top + 1;
        if (newW < w * 0.25 || newH < h * 0.20) return null;
        if (left <= 4 && top <= 4 && right >= w - 5 && bottom >= h - 5) return null;

        int pad = 10;
        BufferedImage out = new BufferedImage(newW + pad * 2, newH + pad * 2, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(src, pad, pad, newW + pad, newH + pad, left, top, right + 1, bottom + 1, null);
        g.dispose();
        return out;
    }

    private boolean isUniformMarginRow(BufferedImage img, int y) {
        int w = img.getWidth();
        int minL = 255, maxL = 0;
        long sum = 0;
        int count = 0;
        int step = Math.max(1, w / 80);
        for (int x = 0; x < w; x += step) {
            int l = pixelLum(img.getRGB(x, y));
            if (l < minL) minL = l;
            if (l > maxL) maxL = l;
            sum += l;
            count++;
        }
        int mean = (int) (sum / Math.max(1, count));
        return (maxL - minL) <= 24 && (mean < 55 || mean > 240);
    }

    private boolean isUniformMarginCol(BufferedImage img, int x, int top, int bottom) {
        int minL = 255, maxL = 0;
        long sum = 0;
        int count = 0;
        int step = Math.max(1, (bottom - top + 1) / 80);
        for (int y = top; y <= bottom; y += step) {
            int l = pixelLum(img.getRGB(x, y));
            if (l < minL) minL = l;
            if (l > maxL) maxL = l;
            sum += l;
            count++;
        }
        int mean = (int) (sum / Math.max(1, count));
        return (maxL - minL) <= 24 && (mean < 55 || mean > 240);
    }

    private int pixelLum(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return (r * 30 + g * 59 + b * 11) / 100;
    }

    private BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) {
            return src;
        }
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, src.getWidth(), src.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private BufferedImage resizeBicubic(BufferedImage src, int width, int height) {
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, width, height, null);
        g.dispose();
        return out;
    }

    /**
     * Detects a tilted/perspective bright timetable poster or document sheet against a darker/textured
     * surround and rectifies it via an 8-DOF planar homography when genuine perspective skew exists.
     */
    private BufferedImage tryPerspectiveRectify(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int sampleW = 360;
        int sampleH = Math.max(60, (int) Math.round(h * (sampleW / (double) w)));
        BufferedImage small = resizeBicubic(src, sampleW, sampleH);

        int[] lum = new int[sampleW * sampleH];
        int[] hist = new int[256];
        for (int y = 0; y < sampleH; y++) {
            for (int x = 0; x < sampleW; x++) {
                int rgb = small.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int v = (r * 30 + g * 59 + b * 11) / 100;
                lum[y * sampleW + x] = v;
                hist[v]++;
            }
        }

        // Check border brightness vs center brightness; flat full-frame documents have bright edges everywhere
        int borderSum = 0;
        int borderCount = 0;
        for (int x = 0; x < sampleW; x++) {
            borderSum += lum[x] + lum[(sampleH - 1) * sampleW + x];
            borderCount += 2;
        }
        for (int y = 0; y < sampleH; y++) {
            borderSum += lum[y * sampleW] + lum[y * sampleW + sampleW - 1];
            borderCount += 2;
        }
        double borderMean = borderSum / (double) Math.max(1, borderCount);
        int centerSum = 0;
        int centerCount = 0;
        for (int y = sampleH / 4; y < (3 * sampleH) / 4; y++) {
            for (int x = sampleW / 4; x < (3 * sampleW) / 4; x++) {
                centerSum += lum[y * sampleW + x];
                centerCount++;
            }
        }
        double centerMean = centerSum / (double) Math.max(1, centerCount);
        if (centerMean - borderMean < 14) {
            return null;
        }

        int threshold = otsuThreshold(hist, sampleW * sampleH);
        threshold = Math.max(140, Math.min(230, (int) Math.round((threshold + centerMean) * 0.5 - 15)));

        boolean[] mask = new boolean[sampleW * sampleH];
        for (int i = 0; i < mask.length; i++) {
            mask[i] = lum[i] >= threshold;
        }

        // Find largest 4-connected bright component
        int[] compId = new int[mask.length];
        int bestComp = 0;
        int bestSize = 0;
        int[] queue = new int[mask.length];
        int currentId = 0;
        for (int i = 0; i < mask.length; i++) {
            if (!mask[i] || compId[i] != 0) continue;
            currentId++;
            int head = 0, tail = 0;
            queue[tail++] = i;
            compId[i] = currentId;
            while (head < tail) {
                int p = queue[head++];
                int px = p % sampleW;
                int py = p / sampleW;
                if (px > 0 && mask[p - 1] && compId[p - 1] == 0) { compId[p - 1] = currentId; queue[tail++] = p - 1; }
                if (px + 1 < sampleW && mask[p + 1] && compId[p + 1] == 0) { compId[p + 1] = currentId; queue[tail++] = p + 1; }
                if (py > 0 && mask[p - sampleW] && compId[p - sampleW] == 0) { compId[p - sampleW] = currentId; queue[tail++] = p - sampleW; }
                if (py + 1 < sampleH && mask[p + sampleW] && compId[p + sampleW] == 0) { compId[p + sampleW] = currentId; queue[tail++] = p + sampleW; }
            }
            if (tail > bestSize) {
                bestSize = tail;
                bestComp = currentId;
            }
        }

        double areaRatio = bestSize / (double) (sampleW * sampleH);
        if (bestComp == 0 || areaRatio < 0.30 || areaRatio > 0.96) {
            return null;
        }

        // Collect boundary points of largest component and find 4 extreme corners using diagonal projections
        double minSum = Double.POSITIVE_INFINITY, maxSum = Double.NEGATIVE_INFINITY;
        double minDiff = Double.POSITIVE_INFINITY, maxDiff = Double.NEGATIVE_INFINITY;
        int tlX = 0, tlY = 0, brX = 0, brY = 0, trX = 0, trY = 0, blX = 0, blY = 0;

        for (int y = 0; y < sampleH; y++) {
            for (int x = 0; x < sampleW; x++) {
                int p = y * sampleW + x;
                if (compId[p] != bestComp) continue;
                double sum = x + y;
                double diff = x - y;
                if (sum < minSum) { minSum = sum; tlX = x; tlY = y; }
                if (sum > maxSum) { maxSum = sum; brX = x; brY = y; }
                if (diff > maxDiff) { maxDiff = diff; trX = x; trY = y; }
                if (diff < minDiff) { minDiff = diff; blX = x; blY = y; }
            }
        }

        double sx = w / (double) sampleW;
        double sy = h / (double) sampleH;
        double[] tl = { tlX * sx, tlY * sy };
        double[] tr = { trX * sx, trY * sy };
        double[] br = { brX * sx, brY * sy };
        double[] bl = { blX * sx, blY * sy };

        double topAngle = Math.toDegrees(Math.atan2(tr[1] - tl[1], tr[0] - tl[0]));
        double botAngle = Math.toDegrees(Math.atan2(br[1] - bl[1], br[0] - bl[0]));
        double leftAngle = Math.toDegrees(Math.atan2(bl[0] - tl[0], bl[1] - tl[1]));
        double rightAngle = Math.toDegrees(Math.atan2(br[0] - tr[0], br[1] - tr[1]));

        boolean tilted = Math.abs(topAngle) > 1.2 || Math.abs(botAngle) > 1.2
                || Math.abs(leftAngle) > 1.2 || Math.abs(rightAngle) > 1.2
                || Math.abs(topAngle - botAngle) > 1.2;
        if (!tilted) {
            return null;
        }

        int outW = (int) Math.round(Math.max(dist(tl, tr), dist(bl, br)));
        int outH = (int) Math.round(Math.max(dist(tl, bl), dist(tr, br)));
        if (outW < w * 0.35 || outH < h * 0.35 || outW > w * 1.8 || outH > h * 1.8) {
            return null;
        }

        // Map destination rectangle -> source quad
        double[][] dstPts = { {0, 0}, {outW - 1.0, 0}, {outW - 1.0, outH - 1.0}, {0, outH - 1.0} };
        double[][] srcPts = { tl, tr, br, bl };
        double[] hMat = computeHomography(dstPts, srcPts);
        if (hMat == null) {
            return null;
        }

        BufferedImage out = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < outH; y++) {
            for (int x = 0; x < outW; x++) {
                double denom = hMat[6] * x + hMat[7] * y + 1.0;
                if (Math.abs(denom) < 1e-6) {
                    out.setRGB(x, y, 0xFFFFFF);
                    continue;
                }
                double u = (hMat[0] * x + hMat[1] * y + hMat[2]) / denom;
                double v = (hMat[3] * x + hMat[4] * y + hMat[5]) / denom;
                out.setRGB(x, y, sampleBilinear(src, u, v));
            }
        }
        return out;
    }

    private double dist(double[] a, double[] b) {
        return Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    private int sampleBilinear(BufferedImage img, double x, double y) {
        int w = img.getWidth();
        int h = img.getHeight();
        if (x < 0 || y < 0 || x >= w - 1 || y >= h - 1) {
            int cx = Math.max(0, Math.min(w - 1, (int) Math.round(x)));
            int cy = Math.max(0, Math.min(h - 1, (int) Math.round(y)));
            return img.getRGB(cx, cy);
        }
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;

        int c00 = img.getRGB(x0, y0);
        int c10 = img.getRGB(x0 + 1, y0);
        int c01 = img.getRGB(x0, y0 + 1);
        int c11 = img.getRGB(x0 + 1, y0 + 1);

        int r = bilinearChannel((c00 >> 16) & 0xFF, (c10 >> 16) & 0xFF, (c01 >> 16) & 0xFF, (c11 >> 16) & 0xFF, fx, fy);
        int g = bilinearChannel((c00 >> 8) & 0xFF, (c10 >> 8) & 0xFF, (c01 >> 8) & 0xFF, (c11 >> 8) & 0xFF, fx, fy);
        int b = bilinearChannel(c00 & 0xFF, c10 & 0xFF, c01 & 0xFF, c11 & 0xFF, fx, fy);
        return (r << 16) | (g << 8) | b;
    }

    private int bilinearChannel(int v00, int v10, int v01, int v11, double fx, double fy) {
        double top = v00 + fx * (v10 - v00);
        double bot = v01 + fx * (v11 - v01);
        return Math.max(0, Math.min(255, (int) Math.round(top + fy * (bot - top))));
    }

    private double[] computeHomography(double[][] src, double[][] dst) {
        double[][] a = new double[8][9];
        for (int i = 0; i < 4; i++) {
            double x = src[i][0], y = src[i][1];
            double u = dst[i][0], v = dst[i][1];
            a[2 * i] = new double[]{x, y, 1, 0, 0, 0, -u * x, -u * y, u};
            a[2 * i + 1] = new double[]{0, 0, 0, x, y, 1, -v * x, -v * y, v};
        }
        for (int col = 0; col < 8; col++) {
            int pivot = col;
            for (int r = col + 1; r < 8; r++) {
                if (Math.abs(a[r][col]) > Math.abs(a[pivot][col])) {
                    pivot = r;
                }
            }
            if (Math.abs(a[pivot][col]) < 1e-9) return null;
            double[] tmp = a[col];
            a[col] = a[pivot];
            a[pivot] = tmp;
            double div = a[col][col];
            for (int c = col; c < 9; c++) a[col][c] /= div;
            for (int r = 0; r < 8; r++) {
                if (r == col) continue;
                double factor = a[r][col];
                for (int c = col; c < 9; c++) a[r][c] -= factor * a[col][c];
            }
        }
        double[] h = new double[8];
        for (int i = 0; i < 8; i++) h[i] = a[i][8];
        return h;
    }

    private double estimateSkewAngle(BufferedImage src) {
        int sampleW = Math.min(480, src.getWidth());
        int sampleH = Math.max(60, (int) Math.round(src.getHeight() * (sampleW / (double) src.getWidth())));
        BufferedImage small = resizeBicubic(src, sampleW, sampleH);
        int[] lum = new int[sampleW * sampleH];
        for (int y = 0; y < sampleH; y++) {
            for (int x = 0; x < sampleW; x++) {
                lum[y * sampleW + x] = pixelLum(small.getRGB(x, y));
            }
        }
        int xStart = (int) (sampleW * 0.12);
        int xEnd = (int) (sampleW * 0.92);
        int yStart = (int) (sampleH * 0.08);
        int yEnd = (int) (sampleH * 0.88);
        int[] edges = new int[sampleW * sampleH];
        int[] darkText = new int[sampleW * sampleH];
        int darkCount = 0;
        for (int y = Math.max(1, yStart); y < Math.min(sampleH - 1, yEnd); y++) {
            for (int x = Math.max(1, xStart); x < Math.min(sampleW - 1, xEnd); x++) {
                int gy = Math.abs(lum[(y + 1) * sampleW + x] - lum[(y - 1) * sampleW + x]);
                if (gy > 22) {
                    edges[y * sampleW + x] = 1;
                }
                if (lum[y * sampleW + x] < 130) {
                    darkText[y * sampleW + x] = 1;
                    darkCount++;
                }
            }
        }
        int[] signal = darkCount > (sampleW * sampleH) / 200 ? darkText : edges;
        double zeroScore = projectionVariance(signal, sampleW, sampleH, 0.0);
        double bestAngle = 0.0;
        double bestScore = zeroScore;
        for (double angle = -12.0; angle <= 12.0; angle += 0.5) {
            if (Math.abs(angle) < 0.25) continue;
            double score = projectionVariance(signal, sampleW, sampleH, angle);
            if (score > bestScore) {
                bestScore = score;
                bestAngle = angle;
            }
        }
        return bestScore > zeroScore * 1.04 ? bestAngle : 0.0;
    }

    private double projectionVariance(int[] binary, int w, int h, double angleDeg) {
        double rad = Math.toRadians(angleDeg);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        int cx = w / 2;
        int cy = h / 2;
        int[] profile = new int[h];
        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < w; x += 2) {
                if (binary[y * w + x] == 0) continue;
                int ry = (int) Math.round((x - cx) * sin + (y - cy) * cos + cy);
                if (ry >= 0 && ry < h) profile[ry]++;
            }
        }
        double mean = 0;
        for (int v : profile) mean += v;
        mean /= h;
        double var = 0;
        for (int v : profile) {
            double d = v - mean;
            var += d * d;
        }
        return var / h;
    }

    private BufferedImage rotateImage(BufferedImage src, double angleDeg) {
        double rad = Math.toRadians(angleDeg);
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.rotate(rad, w / 2.0, h / 2.0);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private BufferedImage toEnhancedGrayscale(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] raw = new int[w * h];
        int[] hist = new int[256];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = src.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                // Blend luminance with darkest channel so colored headers (e.g., blue/green text) stay high-contrast
                int lum = (r * 30 + g * 59 + b * 11) / 100;
                int minC = Math.min(r, Math.min(g, b));
                int val = (lum * 3 + minC) / 4;
                raw[y * w + x] = val;
                hist[val]++;
            }
        }

        int total = w * h;
        int low = 0;
        int acc = 0;
        for (int i = 0; i < 256; i++) {
            acc += hist[i];
            if (acc >= total * 0.015) { low = i; break; }
        }
        int high = 255;
        acc = 0;
        for (int i = 255; i >= 0; i--) {
            acc += hist[i];
            if (acc >= total * 0.02) { high = i; break; }
        }
        int span = Math.max(16, high - low);

        BufferedImage gray = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        var raster = gray.getRaster();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = raw[y * w + x];
                int stretched = Math.max(0, Math.min(255, ((v - low) * 255) / span));
                raster.setSample(x, y, 0, stretched);
            }
        }
        return gray;
    }

    private BufferedImage denoise3x3(BufferedImage gray) {
        int w = gray.getWidth();
        int h = gray.getHeight();
        var src = gray.getRaster();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        var dst = out.getRaster();
        int[] window = new int[9];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) {
                    dst.setSample(x, y, 0, src.getSample(x, y, 0));
                    continue;
                }
                int center = src.getSample(x, y, 0);
                int k = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        window[k++] = src.getSample(x + dx, y + dy, 0);
                    }
                }
                Arrays.sort(window);
                int median = window[4];
                // Only remove isolated salt/pepper impulse noise; preserve sharp letter corners like M/W/A
                int val = Math.abs(center - median) > 95 ? median : center;
                dst.setSample(x, y, 0, val);
            }
        }
        return out;
    }

    /**
     * Removes long straight dark table grid lines (>= 45% span) while leaving all text intact,
     * preventing Tesseract from merging adjacent characters/cells with border strokes.
     */
    private BufferedImage eraseLongGridLines(BufferedImage gray) {
        int w = gray.getWidth();
        int h = gray.getHeight();
        var src = gray.getRaster();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        var dst = out.getRaster();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                dst.setSample(x, y, 0, src.getSample(x, y, 0));
            }
        }

        int minHorizRun = (int) (w * 0.42);
        for (int y = 2; y < h - 2; y++) {
            int run = 0;
            int runStart = 0;
            for (int x = 0; x <= w; x++) {
                boolean darkLinePixel = x < w && src.getSample(x, y, 0) < 165
                        && (src.getSample(x, y - 2, 0) > 185 || src.getSample(x, y + 2, 0) > 185);
                if (darkLinePixel) {
                    if (run == 0) runStart = x;
                    run++;
                } else {
                    if (run >= minHorizRun) {
                        for (int lx = runStart; lx < x; lx++) {
                            int bg = Math.max(src.getSample(lx, y - 2, 0), src.getSample(lx, y + 2, 0));
                            for (int dy = -1; dy <= 1; dy++) {
                                if (src.getSample(lx, y + dy, 0) < 175) {
                                    dst.setSample(lx, y + dy, 0, Math.min(255, Math.max(220, bg)));
                                }
                            }
                        }
                    }
                    run = 0;
                }
            }
        }

        int minVertRun = (int) (h * 0.42);
        for (int x = 2; x < w - 2; x++) {
            int run = 0;
            int runStart = 0;
            for (int y = 0; y <= h; y++) {
                boolean darkLinePixel = y < h && src.getSample(x, y, 0) < 165
                        && (src.getSample(x - 2, y, 0) > 185 || src.getSample(x + 2, y, 0) > 185);
                if (darkLinePixel) {
                    if (run == 0) runStart = y;
                    run++;
                } else {
                    if (run >= minVertRun) {
                        for (int ly = runStart; ly < y; ly++) {
                            int bg = Math.max(src.getSample(x - 2, ly, 0), src.getSample(x + 2, ly, 0));
                            for (int dx = -1; dx <= 1; dx++) {
                                if (src.getSample(x + dx, ly, 0) < 175) {
                                    dst.setSample(x + dx, ly, 0, Math.min(255, Math.max(220, bg)));
                                }
                            }
                        }
                    }
                    run = 0;
                }
            }
        }
        return out;
    }

    private GridBounds detectGridBoundaries(BufferedImage gray) {
        int w = gray.getWidth();
        int h = gray.getHeight();
        var raster = gray.getRaster();

        double[] rowLineScore = new double[h];
        double[] colLineScore = new double[w];
        for (int y = 2; y < h - 2; y++) {
            int hits = 0;
            for (int x = 0; x < w; x += 2) {
                if (raster.getSample(x, y, 0) < 165
                        && (raster.getSample(x, y - 2, 0) > 185 || raster.getSample(x, y + 2, 0) > 185)) {
                    hits++;
                }
            }
            rowLineScore[y] = (hits * 2.0) / Math.max(1, w);
        }
        for (int x = 2; x < w - 2; x++) {
            int hits = 0;
            for (int y = 0; y < h; y += 2) {
                if (raster.getSample(x, y, 0) < 165
                        && (raster.getSample(x - 2, y, 0) > 185 || raster.getSample(x + 2, y, 0) > 185)) {
                    hits++;
                }
            }
            colLineScore[x] = (hits * 2.0) / Math.max(1, h);
        }

        List<Integer> rowPeaks = findPeaks(rowLineScore, Math.max(20, h / 25), 0.35);
        List<Integer> colPeaks = findPeaks(colLineScore, Math.max(20, w / 20), 0.35);
        int left = colPeaks.isEmpty() ? 0 : colPeaks.get(0);
        int right = colPeaks.isEmpty() ? w : colPeaks.get(colPeaks.size() - 1);
        int top = rowPeaks.isEmpty() ? 0 : rowPeaks.get(0);
        int bottom = rowPeaks.isEmpty() ? h : rowPeaks.get(rowPeaks.size() - 1);
        return new GridBounds(left, top, right, bottom, rowPeaks, colPeaks);
    }

    private List<Integer> findPeaks(double[] signal, int minDist, double minHeight) {
        List<Integer> peaks = new ArrayList<>();
        for (int i = 2; i < signal.length - 2; i++) {
            if (signal[i] >= minHeight
                    && signal[i] >= signal[i - 1]
                    && signal[i] >= signal[i + 1]) {
                if (!peaks.isEmpty() && i - peaks.get(peaks.size() - 1) < minDist) {
                    int prevIdx = peaks.get(peaks.size() - 1);
                    if (signal[i] > signal[prevIdx]) {
                        peaks.set(peaks.size() - 1, i);
                    }
                } else {
                    peaks.add(i);
                }
            }
        }
        return peaks;
    }

    private int otsuThreshold(int[] hist, int total) {
        double sum = 0;
        for (int i = 0; i < 256; i++) sum += i * hist[i];
        double sumB = 0;
        int wB = 0;
        double maxVar = 0;
        int best = 128;
        for (int t = 0; t < 256; t++) {
            wB += hist[t];
            if (wB == 0) continue;
            int wF = total - wB;
            if (wF == 0) break;
            sumB += t * hist[t];
            double mB = sumB / wB;
            double mF = (sum - sumB) / wF;
            double var = (double) wB * wF * (mB - mF) * (mB - mF);
            if (var > maxVar) {
                maxVar = var;
                best = t;
            }
        }
        return best;
    }

    private int readJpegExifOrientation(byte[] bytes) {
        if (bytes.length < 12 || (bytes[0] & 0xFF) != 0xFF || (bytes[1] & 0xFF) != 0xD8) {
            return 1;
        }
        int pos = 2;
        while (pos + 4 < bytes.length) {
            if ((bytes[pos] & 0xFF) != 0xFF) break;
            int marker = bytes[pos + 1] & 0xFF;
            pos += 2;
            if (marker == 0xD9 || marker == 0xDA) break;
            int segLen = ((bytes[pos] & 0xFF) << 8) | (bytes[pos + 1] & 0xFF);
            if (segLen < 2 || pos + segLen > bytes.length) break;
            if (marker == 0xE1 && segLen >= 14
                    && bytes[pos + 2] == 'E' && bytes[pos + 3] == 'x' && bytes[pos + 4] == 'i' && bytes[pos + 5] == 'f') {
                int tiff = pos + 8;
                boolean little = bytes[tiff] == 'I' && bytes[tiff + 1] == 'I';
                int ifdOffset = readInt(bytes, tiff + 4, little);
                int ifd = tiff + ifdOffset;
                if (ifd + 2 <= pos + segLen) {
                    int count = readShort(bytes, ifd, little);
                    for (int i = 0; i < count; i++) {
                        int entry = ifd + 2 + i * 12;
                        if (entry + 12 > pos + segLen) break;
                        int tag = readShort(bytes, entry, little);
                        if (tag == 0x0112) {
                            return readShort(bytes, entry + 8, little);
                        }
                    }
                }
            }
            pos += segLen;
        }
        return 1;
    }

    private int readShort(byte[] b, int off, boolean little) {
        return little
                ? ((b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8))
                : (((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF));
    }

    private int readInt(byte[] b, int off, boolean little) {
        return little
                ? ((b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8) | ((b[off + 2] & 0xFF) << 16) | ((b[off + 3] & 0xFF) << 24))
                : (((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16) | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF));
    }

    private BufferedImage applyExifOrientation(BufferedImage img, int orientation) {
        int w = img.getWidth();
        int h = img.getHeight();
        return switch (orientation) {
            case 3 -> rotateExact(img, 180, w, h);
            case 6 -> rotateExact(img, 90, h, w);
            case 8 -> rotateExact(img, 270, h, w);
            default -> img;
        };
    }

    private BufferedImage rotateExact(BufferedImage img, int deg, int newW, int newH) {
        BufferedImage out = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, newW, newH);
        if (deg == 90) {
            g.translate(newW, 0);
            g.rotate(Math.PI / 2);
        } else if (deg == 180) {
            g.translate(newW, newH);
            g.rotate(Math.PI);
        } else if (deg == 270) {
            g.translate(0, newH);
            g.rotate(-Math.PI / 2);
        }
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return out;
    }
}

package com.locallens.backend.service;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Service;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;

@Service
public class ImageService {

    // If clear photos show "Blurry", LOWER this. If blurry ones show "Clear", RAISE it.
    private static final double BLUR_THRESHOLD = 60.0;

    // Very small images are usually thumbnails or screenshots, not phone photos
    private static final int MIN_WIDTH = 320;

    // A gallery photo only counts as "recent" if the camera stamped it within this many hours
    private static final long RECENT_HOURS = 72;

    // If one of these names is written inside the file, the image was edited or generated
    private static final String[] EDIT_TOOLS = {
        "photoshop", "gimp", "canva", "midjourney", "stable diffusion",
        "dall-e", "dalle", "firefly", "picsart"
    };

    private static final DateTimeFormatter FMT =
        DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);

    // ============================================================
    // STEP 1: measure facts about the file
    // ============================================================
    public Map<String, Object> analyze(byte[] bytes) {
        Map<String, Object> result = new HashMap<>();
        result.put("hash", sha256(bytes));
        result.put("clarity", "Unknown");
        result.put("sharpness", 0);

        // ---- clarity (edge sharpness) ----
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img != null) {
                if (img.getWidth() < MIN_WIDTH) {
                    result.put("clarity", "Too small");
                } else {
                    double sharpness = laplacianVariance(img);
                    System.out.println("Image sharpness score = " + Math.round(sharpness));
                    result.put("sharpness", (int) Math.round(sharpness));
                    result.put("clarity", sharpness >= BLUR_THRESHOLD ? "Clear" : "Blurry");
                }
            }
        } catch (Exception ignored) {
        }

        // ---- camera data hidden inside the file (EXIF) ----
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(bytes));
            ExifIFD0Directory ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            ExifSubIFDDirectory sub = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);

            if (ifd0 != null) {
                String make = ifd0.getString(ExifIFD0Directory.TAG_MAKE);
                String model = ifd0.getString(ExifIFD0Directory.TAG_MODEL);
                String software = ifd0.getString(ExifIFD0Directory.TAG_SOFTWARE);

                String mk = make == null ? "" : make.trim();
                String md = model == null ? "" : model.trim();
                String camera = md.toLowerCase().startsWith(mk.toLowerCase()) ? md : (mk + " " + md).trim();
                if (!camera.isBlank()) result.put("camera", camera);

                if (software != null) {
                    String s = software.toLowerCase();
                    for (String tool : EDIT_TOOLS) {
                        if (s.contains(tool)) {
                            result.put("editor", software.trim());
                            break;
                        }
                    }
                }
            }

            if (sub != null) {
                Date taken = sub.getDateOriginal();
                if (taken != null) {
                    result.put("takenAt", LocalDateTime.ofInstant(taken.toInstant(), ZoneId.systemDefault()));
                }
            }
        } catch (Exception ignored) {
            // no EXIF in this file (screenshots, downloads, most AI images, WhatsApp copies)
        }

        return result;
    }

    // ============================================================
    // STEP 2: turn the facts into a verdict + reasons
    // ============================================================
    public Map<String, String> verify(Map<String, Object> a, String source, boolean duplicate) {
        List<String> notes = new ArrayList<>();

        String clarity = (String) a.get("clarity");
        boolean clear = "Clear".equals(clarity);
        String camera = (String) a.get("camera");
        String editor = (String) a.get("editor");
        LocalDateTime taken = (LocalDateTime) a.get("takenAt");
        boolean recent = taken != null
            && Math.abs(Duration.between(taken, LocalDateTime.now()).toHours()) <= RECENT_HOURS;

        String verdict;

        if (duplicate || editor != null) {
            verdict = "Warning";
            if (duplicate) notes.add("This exact photo is already attached to another report");
            if (editor != null) notes.add("File shows it was edited or generated with " + editor);
            if (!clear) notes.add(clarityNote(clarity));

        } else if ("camera".equals(source)) {
            if (clear) {
                verdict = "Verified";
                notes.add("Captured live inside the app");
                notes.add("Image is clear");
            } else {
                verdict = "Unverified";
                notes.add("Captured live inside the app");
                notes.add(clarityNote(clarity));
            }

        } else {
            // uploaded from files
            if (camera != null && recent && clear) {
                verdict = "Likely Real";
                notes.add("Camera data found (" + camera + ")");
                notes.add("Taken " + taken.format(FMT));
                notes.add("Image is clear");
            } else {
                verdict = "Unverified";
                notes.add("Uploaded from files, not captured live");
                if (camera == null) {
                    notes.add("No camera data found. It may be downloaded, a screenshot, edited or AI-generated");
                } else if (taken == null) {
                    notes.add("Camera data found (" + camera + ") but no date");
                } else if (!recent) {
                    notes.add("Photo was taken on " + taken.format(FMT) + ", which is not recent");
                }
                if (!clear) notes.add(clarityNote(clarity));
            }
        }

        Map<String, String> out = new HashMap<>();
        out.put("verdict", verdict);
        out.put("notes", String.join(" | ", notes));
        return out;
    }

    private String clarityNote(String clarity) {
        if ("Blurry".equals(clarity)) return "Image looks blurry";
        if ("Too small".equals(clarity)) return "Image is very small";
        return "Image quality could not be checked";
    }

    // ============================================================
    // HELPERS
    // ============================================================
    private String sha256(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest(bytes)) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    // Sharp photos have strong edges (high Laplacian variance). Blurry ones don't.
    private double laplacianVariance(BufferedImage src) {
        int maxW = 640;
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = w > maxW ? (double) maxW / w : 1.0;
        int nw = Math.max(3, (int) (w * scale));
        int nh = Math.max(3, (int) (h * scale));

        BufferedImage gray = new BufferedImage(nw, nh, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = gray.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();

        double sum = 0;
        double sumSq = 0;
        long n = 0;

        for (int y = 1; y < nh - 1; y++) {
            for (int x = 1; x < nw - 1; x++) {
                int c = gray.getRaster().getSample(x, y, 0);
                int lap = 4 * c
                        - gray.getRaster().getSample(x - 1, y, 0)
                        - gray.getRaster().getSample(x + 1, y, 0)
                        - gray.getRaster().getSample(x, y - 1, 0)
                        - gray.getRaster().getSample(x, y + 1, 0);
                sum += lap;
                sumSq += (double) lap * lap;
                n++;
            }
        }

        double mean = sum / n;
        return (sumSq / n) - (mean * mean);
    }
}

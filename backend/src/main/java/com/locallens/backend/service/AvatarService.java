package com.locallens.backend.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

// Profile pictures: validated, cropped to a square, shrunk to 256 px and re-encoded as JPEG.
// Re-encoding removes hidden camera and GPS data from the file.
@Service
public class AvatarService {

    private static final Path DIR = Paths.get("uploads", "avatars");
    private static final Pattern ID = Pattern.compile("^[0-9a-f]{16}$");
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int SIZE = 256;
    private static final String NOT_IMAGE = "That file is not a supported picture. Please use a JPG, PNG or GIF.";

    public void save(String memberId, byte[] bytes) {
        checkId(memberId);
        if (bytes == null || bytes.length == 0) throw bad("Choose a picture first.");
        if (bytes.length > MAX_BYTES) throw bad("The picture is too large (maximum 5 MB).");

        BufferedImage src;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw bad(NOT_IMAGE);

            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase();
                if (!(format.contains("jpeg") || format.contains("jpg") || format.equals("png") || format.equals("gif"))) {
                    throw bad(NOT_IMAGE);
                }
                reader.setInput(in, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w < 64 || h < 64) throw bad("The picture is too small (at least 64 x 64 pixels).");
                if ((long) w * h > 25_000_000L) throw bad("The picture has too many pixels. Please choose a smaller one.");
                src = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw bad(NOT_IMAGE);
        }
        if (src == null) throw bad(NOT_IMAGE);

        int side = Math.min(src.getWidth(), src.getHeight());
        BufferedImage square = src.getSubimage((src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);

        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, SIZE, SIZE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(square, 0, 0, SIZE, SIZE, null);
        } finally {
            g.dispose();
        }

        try {
            Files.createDirectories(DIR);
            if (!ImageIO.write(out, "jpg", DIR.resolve(memberId + ".jpg").toFile())) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the picture.");
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the picture.");
        }
    }

    public boolean exists(String memberId) {
        return ID.matcher(memberId == null ? "" : memberId).matches() && Files.exists(DIR.resolve(memberId + ".jpg"));
    }

    public long version(String memberId) {
        try {
            return Files.getLastModifiedTime(DIR.resolve(memberId + ".jpg")).toMillis();
        } catch (Exception e) {
            return 0;
        }
    }

    public byte[] read(String memberId) {
        if (!exists(memberId)) return null;
        try {
            return Files.readAllBytes(DIR.resolve(memberId + ".jpg"));
        } catch (IOException e) {
            return null;
        }
    }

    public void delete(String memberId) {
        checkId(memberId);
        try {
            Files.deleteIfExists(DIR.resolve(memberId + ".jpg"));
        } catch (IOException ignored) {
        }
    }

    private void checkId(String memberId) {
        if (memberId == null || !ID.matcher(memberId).matches()) throw bad("Invalid member.");
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
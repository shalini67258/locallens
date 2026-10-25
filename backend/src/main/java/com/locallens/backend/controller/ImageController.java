package com.locallens.backend.controller;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.locallens.backend.model.Post;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.ImageService;

@RestController
@RequestMapping("/api/posts")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class ImageController {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private ImageService imageService;

    // ---------------- UPLOAD + VERIFY ----------------
    @PostMapping("/{id}/photo")
    public ResponseEntity<Map<String, Object>> uploadPhoto(
        @PathVariable Long id,
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "source", defaultValue = "gallery") String source,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> response = new HashMap<>();
        try {
            Post post = postRepository.findById(id).orElse(null);
            if (post == null) {
                response.put("error", "Post not found");
                return ResponseEntity.status(404).body(response);
            }

            // Only the reporter can attach a photo to their report
            String email = getEmailOrNull(authHeader);
            boolean owner = email != null && email.equals(post.getPostedBy());
            boolean anonymousPost = "anonymous".equals(post.getPostedBy());
            if (!owner && !anonymousPost) {
                response.put("error", "Only the reporter can attach a photo");
                return ResponseEntity.status(403).body(response);
            }

            String type = file.getContentType();
            if (type == null || !type.startsWith("image/")) {
                response.put("error", "Only image files are allowed");
                return ResponseEntity.status(400).body(response);
            }

            String ext = switch (type) {
                case "image/png" -> "png";
                case "image/webp" -> "webp";
                case "image/gif" -> "gif";
                default -> "jpg";
            };

            byte[] bytes = file.getBytes();

            Files.createDirectories(Paths.get("uploads"));
            String fileName = id + "_" + System.currentTimeMillis() + "." + ext;
            Files.write(Paths.get("uploads", fileName), bytes);

            String src = "camera".equalsIgnoreCase(source) ? "camera" : "gallery";

            // measure -> compare with other reports -> decide
            Map<String, Object> analysis = imageService.analyze(bytes);
            String hash = (String) analysis.get("hash");
            boolean duplicate = hash != null && postRepository.existsByImageHashAndIdNot(hash, id);
            Map<String, String> verdict = imageService.verify(analysis, src, duplicate);

            post.setImageUrl("/uploads/" + fileName);
            post.setImageSource(src);
            post.setImageClarity((String) analysis.get("clarity"));
            post.setImageSharpness((Integer) analysis.get("sharpness"));
            post.setImageHash(hash);
            post.setImageVerdict(verdict.get("verdict"));
            post.setImageNotes(verdict.get("notes"));
            postRepository.save(post);

            response.put("imageUrl", post.getImageUrl());
            response.put("imageVerdict", post.getImageVerdict());
            response.put("imageNotes", post.getImageNotes());
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("error", "Upload failed: " + e.getMessage());
            return ResponseEntity.status(500).body(response);
        }
    }

    // ---------------- SERVE THE PICTURE ----------------
    // http://localhost:8080/api/posts/photo/<fileName>
    @GetMapping("/photo/{fileName:.+}")
    public ResponseEntity<byte[]> servePhoto(@PathVariable String fileName) {
        try {
            Path dir = Paths.get("uploads").toAbsolutePath().normalize();
            Path file = dir.resolve(fileName).normalize();

            // block "../" tricks and missing files
            if (!file.startsWith(dir) || !Files.exists(file)) {
                return ResponseEntity.notFound().build();
            }

            String lower = fileName.toLowerCase();
            MediaType type = lower.endsWith(".png") ? MediaType.IMAGE_PNG
                : lower.endsWith(".gif") ? MediaType.IMAGE_GIF
                : lower.endsWith(".webp") ? MediaType.parseMediaType("image/webp")
                : MediaType.IMAGE_JPEG;

            return ResponseEntity.ok().contentType(type).body(Files.readAllBytes(file));
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    private String getEmailOrNull(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        try {
            return jwtUtil.extractEmail(authHeader.substring(7));
        } catch (Exception e) {
            return null;
        }
    }
}

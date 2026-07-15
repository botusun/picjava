package com.voidcode.picjava.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.voidcode.picjava.config.AppProperties;
import com.voidcode.picjava.service.AuthService;
import com.voidcode.picjava.service.ImageService;
import com.voidcode.picjava.web.Flash;
import com.voidcode.picjava.web.UploadException;
import com.voidcode.picjava.store.Picture;
import com.voidcode.picjava.store.PictureRepository;
import com.voidcode.picjava.util.AtomicFiles;
import com.voidcode.picjava.util.Ids;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class PictureController {

    private static final Logger log = LoggerFactory.getLogger(PictureController.class);
    private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final AppProperties props;
    private final PictureRepository pictures;
    private final AuthService auth;
    private final ImageService images;

    /**
     * Filenames whose thumbnail generation already failed, so /thumb requests
     * skip straight to serving the original instead of re-decoding on every hit.
     */
    private final Set<String> thumbFailed = ConcurrentHashMap.newKeySet();

    public PictureController(AppProperties props, PictureRepository pictures,
                             AuthService auth, ImageService images) {
        this.props = props;
        this.pictures = pictures;
        this.auth = auth;
        this.images = images;
    }

    @PostMapping("/upload")
    public String upload(@RequestParam(name = "picture", required = false) MultipartFile file,
                         @RequestParam(name = "_csrf", defaultValue = "") String csrf,
                         HttpServletRequest request, HttpServletResponse response) throws IOException {
        AuthService.Auth authInfo = auth.current(request).orElse(null);
        if (authInfo == null) {
            throw new UploadException(HttpStatus.UNAUTHORIZED, "Session expired — reload and log in");
        }
        if (!authInfo.csrfToken().equals(csrf)) {
            throw new UploadException(HttpStatus.FORBIDDEN, "Invalid CSRF token — reload the page");
        }
        if (file == null || file.isEmpty()) {
            throw new UploadException(HttpStatus.BAD_REQUEST, "No file selected");
        }

        byte[] data = file.getBytes();
        ImageService.ImageType type = images.detectType(data).orElse(null);
        if (type == null) {
            throw new UploadException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Only JPEG, PNG, GIF, and WebP images are allowed");
        }

        String id = Ids.newId();
        String filename = id + type.extension();
        String origName = sanitizeOrigName(file.getOriginalFilename(), filename);

        Path uploadDir = props.uploadDir();
        Path destPath = uploadDir.resolve(filename);
        try {
            Files.createDirectories(uploadDir);
            AtomicFiles.write(destPath, data);
        } catch (IOException e) {
            log.error("write upload", e);
            throw new UploadException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to save file");
        }

        ImageService.Dimensions dims = images.dimensions(data);
        Picture pic = new Picture(id, filename, origName, type.mimeType(), data.length,
                dims.width(), dims.height(), Instant.now());
        try {
            pictures.add(pic);
        } catch (DataAccessException e) {
            Files.deleteIfExists(destPath);
            log.error("add picture", e);
            throw new UploadException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to save picture metadata");
        }

        Thread.ofVirtual().start(() -> {
            try {
                images.generateThumbnail(uploadDir, filename, data);
            } catch (IOException e) {
                log.warn("thumbnail file={}", filename, e);
            }
        });

        return flashRedirect(response, "success", "Picture uploaded successfully!", "/dashboard");
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable String id,
                         @RequestParam(name = "_csrf", defaultValue = "") String csrf,
                         HttpServletRequest request, HttpServletResponse response) throws IOException {
        AuthService.Auth authInfo = auth.current(request).orElse(null);
        if (authInfo == null) {
            return "redirect:/login";
        }
        if (!authInfo.csrfToken().equals(csrf)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "invalid CSRF token");
        }

        Picture pic = pictures.deleteById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        Files.deleteIfExists(props.uploadDir().resolve(pic.filename()));
        Files.deleteIfExists(images.thumbPath(props.uploadDir(), pic.filename()));
        thumbFailed.remove(pic.filename());
        return flashRedirect(response, "success", "Picture deleted", "/dashboard");
    }

    @GetMapping("/pics/{filename}")
    public ResponseEntity<Resource> servePic(@PathVariable String filename) throws IOException {
        Path path = resolveValid(filename);
        if (!Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL)
                .lastModified(Files.getLastModifiedTime(path).toInstant())
                .contentType(images.mediaTypeFor(filename))
                .body(new FileSystemResource(path));
    }

    @GetMapping("/thumb/{filename}")
    public ResponseEntity<Resource> serveThumb(@PathVariable String filename) throws IOException {
        Path srcPath = resolveValid(filename);

        Path thumbPath = images.thumbPath(props.uploadDir(), filename);
        if (Files.isRegularFile(thumbPath)) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL)
                    .lastModified(Files.getLastModifiedTime(thumbPath).toInstant())
                    .contentType(MediaType.IMAGE_JPEG)
                    .body(new FileSystemResource(thumbPath));
        }

        if (!Files.isRegularFile(srcPath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (thumbFailed.contains(filename)) {
            return serveOriginal(srcPath, filename);
        }
        byte[] srcData = Files.readAllBytes(srcPath);

        byte[] thumbData;
        try {
            thumbData = images.thumbnailBytes(srcData);
        } catch (IOException | RuntimeException e) {
            // Fall back to serving the original; remember the failure so later
            // requests don't re-decode the same broken image.
            thumbFailed.add(filename);
            log.warn("thumbnail file={}", filename, e);
            return serveOriginal(srcPath, filename);
        }

        try {
            Files.createDirectories(thumbPath.getParent());
            AtomicFiles.write(thumbPath, thumbData);
        } catch (IOException e) {
            log.warn("write thumbnail file={}", filename, e);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL)
                .contentType(MediaType.IMAGE_JPEG)
                .body(new ByteArrayResource(thumbData));
    }

    private ResponseEntity<Resource> serveOriginal(Path srcPath, String filename) throws IOException {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL)
                .lastModified(Files.getLastModifiedTime(srcPath).toInstant())
                .contentType(images.mediaTypeFor(filename))
                .body(new FileSystemResource(srcPath));
    }

    private Path resolveValid(String filename) {
        if (!images.isValidFilename(filename)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return props.uploadDir().resolve(filename);
    }

    private static String sanitizeOrigName(String original, String fallback) {
        if (original == null || original.isBlank()) {
            return fallback;
        }
        String base = Path.of(original).getFileName().toString();
        if (base.isBlank() || base.equals(".")) {
            return fallback;
        }
        return base;
    }

    private String flashRedirect(HttpServletResponse response, String type, String msg, String location) {
        Flash.set(response, type, msg, props.secureCookies());
        return "redirect:" + location;
    }
}

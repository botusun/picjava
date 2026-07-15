package com.voidcode.picjava.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import com.voidcode.picjava.util.AtomicFiles;
import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.util.exif.ExifFilterUtils;
import net.coobird.thumbnailator.util.exif.ExifUtils;
import net.coobird.thumbnailator.util.exif.Orientation;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

@Service
public class ImageService {

    public static final int THUMB_SIZE = 400;
    private static final float THUMB_QUALITY = 0.85f;

    static {
        // Decode from memory instead of spooling every stream to a temp file first.
        ImageIO.setUseCache(false);
    }

    private static final Map<String, MediaType> MEDIA_TYPES = Map.of(
            ".jpg", MediaType.IMAGE_JPEG,
            ".jpeg", MediaType.IMAGE_JPEG,
            ".png", MediaType.IMAGE_PNG,
            ".gif", MediaType.IMAGE_GIF,
            ".webp", MediaType.parseMediaType("image/webp"));

    public record ImageType(String mimeType, String extension) {
    }

    public record Dimensions(int width, int height) {
    }

    /** Sniffs the image type from magic bytes; only JPEG, PNG, GIF, and WebP are accepted. */
    public Optional<ImageType> detectType(byte[] data) {
        if (data.length < 12) {
            return Optional.empty();
        }
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return Optional.of(new ImageType("image/jpeg", ".jpg"));
        }
        if (startsWith(data, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})) {
            return Optional.of(new ImageType("image/png", ".png"));
        }
        if (startsWith(data, "GIF8".getBytes())) {
            return Optional.of(new ImageType("image/gif", ".gif"));
        }
        if (startsWith(data, "RIFF".getBytes())
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return Optional.of(new ImageType("image/webp", ".webp"));
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Reads image dimensions from the header without decoding pixels; (0, 0) on failure.
     * Dimensions are as displayed: width and height are swapped when the EXIF
     * orientation rotates the image by 90&deg;.
     */
    public Dimensions dimensions(byte[] data) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return new Dimensions(0, 0);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                return swapsDimensions(exifOrientation(reader))
                        ? new Dimensions(height, width)
                        : new Dimensions(width, height);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            return new Dimensions(0, 0);
        }
    }

    private static boolean swapsDimensions(Orientation orientation) {
        return orientation == Orientation.LEFT_TOP
                || orientation == Orientation.RIGHT_TOP
                || orientation == Orientation.RIGHT_BOTTOM
                || orientation == Orientation.LEFT_BOTTOM;
    }

    public boolean isValidFilename(String filename) {
        if (filename.contains("/") || filename.contains("\\") || filename.contains("..")) {
            return false;
        }
        return MEDIA_TYPES.containsKey(extension(filename));
    }

    public MediaType mediaTypeFor(String filename) {
        return MEDIA_TYPES.getOrDefault(extension(filename), MediaType.APPLICATION_OCTET_STREAM);
    }

    private static String extension(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot).toLowerCase(Locale.ROOT);
    }

    public Path thumbPath(Path uploadDir, String filename) {
        String ext = extension(filename);
        String stem = ext.isEmpty() ? filename : filename.substring(0, filename.length() - ext.length());
        return uploadDir.resolve("thumbs").resolve(stem + ".jpg");
    }

    /**
     * Renders a JPEG thumbnail fitting within 400x400, honoring EXIF orientation.
     * Never enlarges; transparency is flattened onto white.
     *
     * <p>Large images are decoded with source subsampling so a hi-res photo never
     * has to be inflated to full resolution just to be shrunk back down. The
     * decoded copy is kept at &ge; 2x the target size so quality is unaffected.
     */
    public byte[] thumbnailBytes(byte[] srcData) throws IOException {
        BufferedImage thumb = decodeAndResize(srcData);

        BufferedImage rgb = new BufferedImage(thumb.getWidth(), thumb.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.drawImage(thumb, 0, 0, Color.WHITE, null);
        } finally {
            g.dispose();
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thumbnails.of(rgb).scale(1.0).outputFormat("jpg").outputQuality(THUMB_QUALITY).toOutputStream(out);
        return out.toByteArray();
    }

    private BufferedImage decodeAndResize(byte[] srcData) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(srcData))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new IOException("no image reader for data");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                ImageReadParam param = reader.getDefaultReadParam();
                int subsampling = Math.max(width, height) / (THUMB_SIZE * 2);
                if (subsampling > 1) {
                    param.setSourceSubsampling(subsampling, subsampling, 0, 0);
                }
                BufferedImage img = reader.read(0, param);

                if (width > THUMB_SIZE || height > THUMB_SIZE) {
                    img = Thumbnails.of(img).size(THUMB_SIZE, THUMB_SIZE).asBufferedImage();
                }

                // The fit box is square, so orienting after the resize yields the
                // same result as before it, on far fewer pixels.
                Orientation orientation = exifOrientation(reader);
                if (orientation != null && orientation != Orientation.TOP_LEFT) {
                    img = ExifFilterUtils.getFilterForOrientation(orientation).apply(img);
                }
                return img;
            } finally {
                reader.dispose();
            }
        }
    }

    private static Orientation exifOrientation(ImageReader reader) {
        try {
            return ExifUtils.getExifOrientation(reader, 0);
        } catch (Exception e) {
            return null;
        }
    }

    public void generateThumbnail(Path uploadDir, String filename, byte[] srcData) throws IOException {
        byte[] thumbData = thumbnailBytes(srcData);
        Path tp = thumbPath(uploadDir, filename);
        Files.createDirectories(tp.getParent());
        AtomicFiles.write(tp, thumbData);
    }
}

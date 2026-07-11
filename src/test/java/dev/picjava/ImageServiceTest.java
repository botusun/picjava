package dev.picjava;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import dev.picjava.image.ImageService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImageServiceTest {

    private final ImageService images = new ImageService();

    private static byte[] pngBytes(int width, int height) throws IOException {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void detectsJpegMagicBytes() {
        byte[] data = new byte[12];
        data[0] = (byte) 0xFF;
        data[1] = (byte) 0xD8;
        data[2] = (byte) 0xFF;
        assertThat(images.detectType(data)).hasValueSatisfying(t -> {
            assertThat(t.mimeType()).isEqualTo("image/jpeg");
            assertThat(t.extension()).isEqualTo(".jpg");
        });
    }

    @Test
    void detectsPng() throws IOException {
        assertThat(images.detectType(pngBytes(1, 1)))
                .hasValueSatisfying(t -> assertThat(t.mimeType()).isEqualTo("image/png"));
    }

    @Test
    void detectsGifAndWebp() {
        byte[] gif = "GIF89a......".getBytes();
        assertThat(images.detectType(gif))
                .hasValueSatisfying(t -> assertThat(t.mimeType()).isEqualTo("image/gif"));

        byte[] webp = "RIFF....WEBP".getBytes();
        assertThat(images.detectType(webp))
                .hasValueSatisfying(t -> assertThat(t.mimeType()).isEqualTo("image/webp"));
    }

    @Test
    void rejectsNonImages() {
        assertThat(images.detectType("hello".getBytes())).isEmpty();
        assertThat(images.detectType("not an image at all".getBytes())).isEmpty();
    }

    @Test
    void readsDimensions() throws IOException {
        assertThat(images.dimensions(pngBytes(123, 45)))
                .isEqualTo(new ImageService.Dimensions(123, 45));
        assertThat(images.dimensions("garbage".getBytes()))
                .isEqualTo(new ImageService.Dimensions(0, 0));
    }

    @Test
    void validatesFilenames() {
        assertThat(images.isValidFilename("abc123.jpg")).isTrue();
        assertThat(images.isValidFilename("abc123.webp")).isTrue();
        assertThat(images.isValidFilename("../etc/passwd.png")).isFalse();
        assertThat(images.isValidFilename("a/b.jpg")).isFalse();
        assertThat(images.isValidFilename("a\\b.jpg")).isFalse();
        assertThat(images.isValidFilename("script.sh")).isFalse();
    }

    @Test
    void thumbnailFitsWithin400AndIsJpeg() throws IOException {
        byte[] thumb = images.thumbnailBytes(pngBytes(800, 600));
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(thumb));
        assertThat(decoded.getWidth()).isEqualTo(400);
        assertThat(decoded.getHeight()).isEqualTo(300);
        assertThat(images.detectType(thumb))
                .hasValueSatisfying(t -> assertThat(t.mimeType()).isEqualTo("image/jpeg"));
    }

    @Test
    void thumbnailDoesNotEnlargeSmallImages() throws IOException {
        byte[] thumb = images.thumbnailBytes(pngBytes(100, 80));
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(thumb));
        assertThat(decoded.getWidth()).isEqualTo(100);
        assertThat(decoded.getHeight()).isEqualTo(80);
    }
}

package com.voidcode.picjava;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import com.voidcode.picjava.service.ImageService;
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

    @Test
    void thumbnailOfLargeImageKeepsAspectRatio() throws IOException {
        // Large enough to trigger the subsampled decode path
        byte[] thumb = images.thumbnailBytes(pngBytes(2000, 1500));
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(thumb));
        assertThat(decoded.getWidth()).isEqualTo(400);
        assertThat(decoded.getHeight()).isEqualTo(300);
    }

    @Test
    void thumbnailHonorsExifOrientation() throws IOException {
        byte[] jpeg = jpegWithExifOrientation(800, 500, 6); // 6 = rotate 90° CW
        byte[] thumb = images.thumbnailBytes(jpeg);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(thumb));
        assertThat(decoded.getWidth()).isEqualTo(250);
        assertThat(decoded.getHeight()).isEqualTo(400);
    }

    /** Encodes a JPEG and splices in an EXIF APP1 segment with the given orientation. */
    private static byte[] jpegWithExifOrientation(int width, int height, int orientation) throws IOException {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream enc = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", enc);
        byte[] jpeg = enc.toByteArray();

        byte[] app1 = {
                'E', 'x', 'i', 'f', 0, 0,
                'M', 'M', 0, 42, 0, 0, 0, 8,           // big-endian TIFF header, IFD0 at offset 8
                0, 1,                                   // one IFD entry
                0x01, 0x12, 0, 3, 0, 0, 0, 1,           // tag 0x0112 (orientation), type SHORT, count 1
                0, (byte) orientation, 0, 0,
                0, 0, 0, 0                              // no next IFD
        };
        // Like camera output: SOI, then EXIF APP1 first (replacing the JFIF APP0)
        int rest = 2;
        if ((jpeg[2] & 0xFF) == 0xFF && (jpeg[3] & 0xFF) == 0xE0) {
            rest = 4 + (((jpeg[4] & 0xFF) << 8) | (jpeg[5] & 0xFF));
        }
        int len = app1.length + 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        out.write(0xFF);
        out.write(0xE1);
        out.write(len >> 8);
        out.write(len & 0xFF);
        out.writeBytes(app1);
        out.write(jpeg, rest, jpeg.length - rest);
        return out.toByteArray();
    }
}

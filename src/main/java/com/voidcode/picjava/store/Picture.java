package com.voidcode.picjava.store;

import java.time.Instant;

public record Picture(
        String id,
        String filename,
        String origName,
        String mimeType,
        long size,
        int width,
        int height,
        Instant uploadedAt) {
}

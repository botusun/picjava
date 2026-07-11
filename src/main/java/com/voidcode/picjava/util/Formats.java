package com.voidcode.picjava.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Formats {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.ENGLISH)
                    .withZone(ZoneId.systemDefault());

    private Formats() {
    }

    public static String size(long n) {
        if (n >= 1L << 20) {
            return String.format(Locale.ENGLISH, "%.1f MB", n / (double) (1L << 20));
        }
        if (n >= 1L << 10) {
            return String.format(Locale.ENGLISH, "%.1f KB", n / (double) (1L << 10));
        }
        return n + " B";
    }

    public static String time(Instant t) {
        return TIME_FORMAT.format(t);
    }

    /** Returns a window of up to 7 page numbers centered on the current page. */
    public static List<Long> visiblePages(long current, long total) {
        final long window = 7;
        long start = Math.max(current - window / 2, 1);
        long end = start + window - 1;
        if (end > total) {
            end = total;
            start = Math.max(end - window + 1, 1);
        }
        List<Long> pages = new ArrayList<>();
        for (long i = start; i <= end; i++) {
            pages.add(i);
        }
        return pages;
    }
}

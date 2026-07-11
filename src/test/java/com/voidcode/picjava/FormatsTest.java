package com.voidcode.picjava;

import java.util.List;

import com.voidcode.picjava.util.Formats;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FormatsTest {

    @Test
    void formatsSizes() {
        assertThat(Formats.size(512)).isEqualTo("512 B");
        assertThat(Formats.size(1536)).isEqualTo("1.5 KB");
        assertThat(Formats.size(5 * 1024 * 1024)).isEqualTo("5.0 MB");
    }

    @Test
    void visiblePagesCentersOnCurrent() {
        assertThat(Formats.visiblePages(1, 3)).containsExactly(1L, 2L, 3L);
        assertThat(Formats.visiblePages(5, 100)).containsExactly(2L, 3L, 4L, 5L, 6L, 7L, 8L);
        assertThat(Formats.visiblePages(100, 100))
                .containsExactly(94L, 95L, 96L, 97L, 98L, 99L, 100L);
        assertThat(Formats.visiblePages(1, 1)).isEqualTo(List.of(1L));
    }
}

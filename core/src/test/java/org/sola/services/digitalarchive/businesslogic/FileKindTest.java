package org.sola.services.digitalarchive.businesslogic;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FileKindTest {

    private static FileKind kind(String contents) {
        return FileKind.of(contents.getBytes(StandardCharsets.ISO_8859_1));
    }

    @Test
    void recognisesFilesByTheirContents() {
        assertEquals(FileKind.PDF, kind("%PDF-1.7 and more"));
        assertEquals(FileKind.PNG, kind("\u0089PNG\r\n\u001a\n..."));
        assertEquals(FileKind.JPG, kind("\u00ff\u00d8\u00ff\u00e0..."));
        assertEquals(FileKind.TIF, kind("II*\0..."));
        assertEquals(FileKind.TIF, kind("MM\0*..."));
    }

    @Test
    void refusesEverythingElse() {
        assertNull(kind("<html><script>"));
        assertNull(kind(" %PDF-1.7"));
        assertNull(kind("%PD"));
        assertNull(kind(""));
        assertNull(FileKind.of(null));
    }
}

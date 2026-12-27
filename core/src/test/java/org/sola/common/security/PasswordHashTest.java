package org.sola.common.security;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PasswordHashTest {

    @Test
    void acceptsOnlyTheRightPassword() {
        String stored = PasswordHash.create("correct horse ā");
        assertTrue(PasswordHash.matches("correct horse ā", stored));
        assertFalse(PasswordHash.matches("correct horse a", stored));
        assertFalse(PasswordHash.matches("", stored));
        assertFalse(PasswordHash.matches(null, stored));
        assertThrows(IllegalArgumentException.class, () -> PasswordHash.create(""));
    }

    @Test
    void samePasswordIsStoredDifferentlyEachTime() {
        assertNotEquals(PasswordHash.create("same"), PasswordHash.create("same"));
    }

    @Test
    void checksOldHashesSeparately() {
        // SHA-256 of "abc", from the published standard
        String old = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assertTrue(PasswordHash.matchesLegacy("abc", old));
        assertFalse(PasswordHash.matchesLegacy("abd", old));
        assertFalse(PasswordHash.matchesLegacy("*", "*"));
        assertFalse(PasswordHash.matches("abc", old), "an old hash must never pass as a new one");
        assertFalse(PasswordHash.matches(old, old));
    }
}

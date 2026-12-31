package org.sola.services.ejb.scheduler.businesslogic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.security.GeneralSecurityException;
import org.junit.jupiter.api.Test;

class SecretTextTest {

    private static final String KEY = "k".repeat(32);

    @Test
    void givesTheTextBackOnlyWithTheSameKeyAndSetting() throws GeneralSecurityException {
        String stored = SecretText.encrypt("pässword", "a", KEY);
        assertFalse(stored.contains("ssword"));
        assertEquals("pässword", SecretText.decrypt(stored, "a", KEY));
        assertNotEquals(stored, SecretText.encrypt("pässword", "a", KEY));
        assertThrows(GeneralSecurityException.class, () -> SecretText.decrypt(stored, "b", KEY));
        assertThrows(GeneralSecurityException.class, () -> SecretText.decrypt(stored, "a", "x".repeat(32)));
        assertThrows(GeneralSecurityException.class, () -> SecretText.decrypt("v1:", "a", KEY));
        assertThrows(GeneralSecurityException.class, () -> SecretText.encrypt("p", "a", "short"));
    }
}

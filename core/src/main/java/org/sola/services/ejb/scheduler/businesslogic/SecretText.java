package org.sola.services.ejb.scheduler.businesslogic;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Encrypts a setting (AES-GCM). The key is outside the database, so a copy of the database does not give the secret away. */
final class SecretText {

    private static final String FORM = "v1:";
    private static final int IV = 12;

    private SecretText() {
    }

    static String encrypt(String text, String name, String key) throws GeneralSecurityException {
        byte[] iv = new byte[IV];
        new SecureRandom().nextBytes(iv);
        byte[] hidden = cipher(Cipher.ENCRYPT_MODE, iv, name, key).doFinal(text.getBytes(StandardCharsets.UTF_8));
        return FORM + Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV + hidden.length).put(iv).put(hidden).array());
    }

    static String decrypt(String stored, String name, String key) throws GeneralSecurityException {
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(FORM.length()));
            byte[] iv = java.util.Arrays.copyOf(all, IV);
            return new String(cipher(Cipher.DECRYPT_MODE, iv, name, key).doFinal(all, IV, all.length - IV), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | IndexOutOfBoundsException ex) {
            throw new GeneralSecurityException("Not an encrypted setting", ex);
        }
    }

    private static Cipher cipher(int mode, byte[] iv, String name, String key) throws GeneralSecurityException {
        if (key == null || key.length() < 32) {
            throw new GeneralSecurityException("No key of at least 32 characters");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)), "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}

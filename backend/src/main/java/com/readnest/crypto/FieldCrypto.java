package com.readnest.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts single database values (for now the owner's PAN number) with AES-256-GCM.
 * Stored form: "enc:v1:" + base64(12-byte nonce + ciphertext + 16-byte tag). Values without the prefix are
 * older plain values: they are read as they are and encrypted the next time the row is saved.
 * The key is KYC_ENCRYPTION_KEY (base64 of 32 random bytes); a real server refuses to start without it.
 */
public final class FieldCrypto {

    public static final String PREFIX = "enc:v1:";
    /** Laptop/test key ONLY. Production refuses it (ProductionChecks). */
    public static final String DEV_KEY = "cmVhZG5lc3QtZGV2LWtleS1ub3QtZm9yLXByb2QhISE=";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static volatile SecretKeySpec key = keyFrom(DEV_KEY);

    private FieldCrypto() {
    }

    /** Called once at start-up by CryptoConfig. */
    public static void useKey(String base64Key) {
        key = keyFrom(base64Key);
    }

    public static SecretKeySpec keyFrom(String base64Key) {
        byte[] k = Base64.getDecoder().decode(base64Key.trim());
        if (k.length != 32) throw new IllegalStateException("KYC_ENCRYPTION_KEY must be base64 of exactly 32 bytes (got " + k.length + ")");
        return new SecretKeySpec(k, "AES");
    }

    public static String encrypt(String plain) {
        if (plain == null || plain.isEmpty() || plain.startsWith(PREFIX)) return plain;
        try {
            byte[] nonce = new byte[12];
            RANDOM.nextBytes(nonce);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.getEncoder().encodeToString(ByteBuffer.allocate(12 + ct.length).put(nonce).put(ct).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt a value", e);
        }
    }

    public static String decrypt(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) return stored;   // empty, or an older plain value
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, all, 0, 12));
            return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Could not decrypt a stored value: wrong KYC_ENCRYPTION_KEY?", e);
        }
    }
}

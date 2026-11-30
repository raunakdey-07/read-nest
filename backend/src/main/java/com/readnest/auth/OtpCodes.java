package com.readnest.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/** 6-digit one-time codes. Only a salted SHA-256 hash is stored, never the code itself. (Unit-tested.) */
public final class OtpCodes {

    private static final SecureRandom RANDOM = new SecureRandom();

    private OtpCodes() {}

    public static String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    public static String newSalt() {
        byte[] b = new byte[16];
        RANDOM.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    public static String hash(String code, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest((salt + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Constant-time compare, so the time taken doesn't reveal how many digits were right. */
    public static boolean matches(String code, String salt, String expectedHash) {
        if (code == null || !code.matches("\\d{6}")) return false;
        return MessageDigest.isEqual(hash(code, salt).getBytes(StandardCharsets.UTF_8), expectedHash.getBytes(StandardCharsets.UTF_8));
    }
}

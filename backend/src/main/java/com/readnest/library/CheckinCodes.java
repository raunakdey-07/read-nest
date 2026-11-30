package com.readnest.library;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * The secret code printed on the library's desk QR poster. A student must scan it (or type the 6 characters)
 * AND be within 300 m to self check-in, so a faked GPS location alone is not enough. (Unit-tested.)
 */
public final class CheckinCodes {

    public static final String PREFIX = "READNEST-CHECKIN:";
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // no 0/O, 1/I
    private static final SecureRandom RANDOM = new SecureRandom();

    private CheckinCodes() {}

    public static String newCode() {
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    /** What the QR contains, e.g. READNEST-CHECKIN:12:K7P2QX */
    public static String qrPayload(long libraryId, String code) {
        return PREFIX + libraryId + ":" + code;
    }

    /** Accepts either the scanned QR text or the typed code; returns just the code (upper case), or null. */
    public static String extract(String scannedOrTyped, long libraryId) {
        if (scannedOrTyped == null) return null;
        String s = scannedOrTyped.trim().toUpperCase(Locale.ROOT).replace(" ", "");
        if (s.startsWith(PREFIX)) {
            String[] parts = s.substring(PREFIX.length()).split(":");
            if (parts.length != 2 || !parts[0].equals(String.valueOf(libraryId))) return null;   // another library's poster
            s = parts[1];
        }
        return s.matches("[A-Z0-9]{6}") ? s : null;
    }

    public static boolean matches(String scannedOrTyped, long libraryId, String expected) {
        String c = extract(scannedOrTyped, libraryId);
        return c != null && expected != null && java.security.MessageDigest.isEqual(c.getBytes(), expected.getBytes());
    }
}

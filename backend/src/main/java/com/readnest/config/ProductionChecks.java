package com.readnest.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Rules that only matter when real users are on the server (app.env=prod).
 * Kept as plain static methods so they are easy to unit-test (ProductionChecksTest).
 */
public final class ProductionChecks {

    /** The invite code that ships in application.properties. Fine on a laptop, never on a real server. */
    public static final String DEFAULT_INVITE_CODE = "READNEST-ADMIN-2026";

    /** The fixed demo logins created on a developer's laptop. None of them may exist on a real server. */
    public static final List<String[]> DEMO_LOGINS = List.of(
            new String[]{"admin@readnest.local", "Admin@123"},
            new String[]{"owner@readnest.local", "Owner@123"},
            new String[]{"owner2@readnest.local", "Owner@123"},
            new String[]{"owner3@readnest.local", "Owner@123"},
            new String[]{"owner4@readnest.local", "Owner@123"});

    public static final int MIN_ADMIN_PASSWORD = 12;

    private ProductionChecks() {
    }

    public static boolean isProd(String env) {
        return "prod".equalsIgnoreCase(env == null ? "" : env.trim());
    }

    /** Can someone sign up as ADMIN with an invite code? Not in production while the code is empty or the default one. */
    public static boolean adminSignupOpen(String env, String inviteCode) {
        if (!isProd(env)) return true;
        return inviteCode != null && !inviteCode.isBlank() && !DEFAULT_INVITE_CODE.equals(inviteCode.trim());
    }

    /** Problem with the first-admin password, or null when it is fine. */
    public static String adminPasswordProblem(String password) {
        if (password == null || password.length() < MIN_ADMIN_PASSWORD)
            return "ADMIN_PASSWORD must be at least " + MIN_ADMIN_PASSWORD + " characters";
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) return "ADMIN_PASSWORD needs letters and numbers";
        for (String[] demo : DEMO_LOGINS) if (demo[1].equals(password)) return "ADMIN_PASSWORD must not be a demo password";
        return null;
    }

    /** Things that still work but that real users will notice. Logged as warnings when the server starts in prod. */
    public static List<String> warnings(String mailHost, String razorpayKeyId, List<String> corsOrigins) {
        List<String> w = new ArrayList<>();
        if (mailHost == null || mailHost.isBlank())
            w.add("SMTP_HOST is not set: login codes are only printed in the server log, real users cannot receive them");
        if (razorpayKeyId == null || razorpayKeyId.isBlank())
            w.add("RAZORPAY_KEY_ID is not set: online payment is switched off (wallet and pay-at-library still work)");
        else if (razorpayKeyId.startsWith("rzp_test_"))
            w.add("Razorpay TEST keys are in use: no real money moves. Use rzp_live_ keys for real payments");
        if (corsOrigins != null && corsOrigins.stream().anyMatch(o -> o.contains("localhost")))
            w.add("CORS_ORIGINS still contains localhost");
        return w;
    }

    /** Settings that only matter with several backend servers (PostgreSQL means the setup is meant to scale). */
    public static List<String> scaleWarnings(boolean postgres, String storageType, String redisUrl, long jwtMinutes) {
        List<String> w = new ArrayList<>();
        if (postgres && !"s3".equalsIgnoreCase(storageType == null ? "" : storageType.trim()))
            w.add("Uploaded files are kept on this server's disk: with more than one server set STORAGE_TYPE=s3");
        if (postgres && (redisUrl == null || redisUrl.isBlank()))
            w.add("Rate limits are counted per server: with more than one server set REDIS_URL");
        if (jwtMinutes > 60)
            w.add("Login tokens last " + jwtMinutes + " minutes: set JWT_EXPIRY_MINUTES=15 (the app renews them with the refresh cookie)");
        return w;
    }
}

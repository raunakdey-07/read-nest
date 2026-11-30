package com.readnest.kyc;

/** Format checks for owner documents. No Spring code, so they are unit-tested (KycRulesTest). */
public final class KycRules {

    /** Bump this when the consent text in OwnerKyc.tsx / Privacy.tsx changes. */
    public static final String CONSENT_VERSION = "2026-11-v1";

    private KycRules() {}

    public static boolean validAadhaar(String digits) {
        return digits != null && digits.matches("\\d{12}");
    }

    /** We never keep the full Aadhaar number - only the last 4 digits. */
    public static String maskAadhaar(String digits) {
        return "XXXX XXXX " + digits.substring(8);
    }

    public static boolean validPan(String pan) {
        return pan != null && pan.matches("[A-Z]{5}[0-9]{4}[A-Z]");
    }

    public static boolean validUpi(String upi) {
        return upi != null && upi.matches("[A-Za-z0-9._-]{2,256}@[A-Za-z]{2,64}");
    }
}

package com.readnest.auth;

import com.readnest.auth.AuthDtos.OtpSent;
import com.readnest.common.ApiException;
import com.readnest.common.Role;
import org.springframework.stereotype.Service;

import java.util.Date;

/**
 * Email one-time codes for "Log in with a code" and "Verify my email".
 * Rules: code valid 10 minutes, 5 wrong tries max, 60 s between sends, 5 sends per hour.
 */
@Service
public class OtpService {

    public static final int EXPIRES_MINUTES = 10;
    public static final int RESEND_SECONDS = 60;
    public static final int MAX_ATTEMPTS = 5;
    public static final int MAX_SENDS_PER_HOUR = 5;

    private final OtpCodeRepository codes;
    private final EmailSender email;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.data.mongodb.core.MongoTemplate mongo;   // atomic "+1 wrong try" (several servers)

    public OtpService(OtpCodeRepository codes, EmailSender email) {
        this.codes = codes;
        this.email = email;
    }

    public static String key(String purpose, Role role, String email) {
        return purpose + ":" + role + ":" + email.trim().toLowerCase();
    }

    /** Create + email a new code. Throws 429-style errors when asked too often. */
    public OtpSent send(String purpose, Role role, String to, boolean reallySend) {
        String id = key(purpose, role, to);
        long now = System.currentTimeMillis();
        OtpCode c = codes.findById(id).orElseGet(OtpCode::new);
        if (c.getId() != null && now - c.getSentAt() < RESEND_SECONDS * 1000L) {
            long wait = RESEND_SECONDS - (now - c.getSentAt()) / 1000;
            throw ApiException.badRequest("Please wait " + wait + " seconds before asking for a new code");
        }
        if (now - c.getHourStartedAt() > 3_600_000L) {
            c.setHourStartedAt(now);
            c.setSentThisHour(0);
        }
        if (c.getSentThisHour() >= MAX_SENDS_PER_HOUR) throw ApiException.badRequest("Too many codes requested. Try again in an hour.");

        if (reallySend) {             // unknown emails get the same answer, but nothing is sent or saved
            String code = OtpCodes.newCode();
            String salt = OtpCodes.newSalt();
            c.setId(id);
            c.setSalt(salt);
            c.setHash(OtpCodes.hash(code, salt));
            c.setAttempts(0);
            c.setSentAt(now);
            c.setSentThisHour(c.getSentThisHour() + 1);
            c.setExpiresAt(new Date(now + EXPIRES_MINUTES * 60_000L));
            codes.save(c);
            String what = purpose.equals("LOGIN") ? "log in to" : "verify your email on";
            email.send(to.trim().toLowerCase(), "Your ReadNest code: " + code,
                    "Your code to " + what + " ReadNest is:\n\n    " + code + "\n\nIt expires in " + EXPIRES_MINUTES
                            + " minutes. If you didn't ask for it, you can ignore this email.\n\n- ReadNest");
        }
        return new OtpSent("If an account exists for this email, we've sent a 6-digit code.", EXPIRES_MINUTES, RESEND_SECONDS, !email.configured());
    }

    /** Checks the code. One successful use deletes it. */
    public void check(String purpose, Role role, String to, String code) {
        String id = key(purpose, role, to);
        OtpCode c = codes.findById(id).orElseThrow(() -> ApiException.unauthorized("Wrong or expired code. Ask for a new one."));
        if (c.getExpiresAt() == null || c.getExpiresAt().getTime() < System.currentTimeMillis()) {
            codes.delete(c);
            throw ApiException.unauthorized("This code has expired. Ask for a new one.");
        }
        if (c.getAttempts() >= MAX_ATTEMPTS) {
            codes.delete(c);
            throw ApiException.unauthorized("Too many wrong tries. Ask for a new code.");
        }
        if (!OtpCodes.matches(code, c.getSalt(), c.getHash())) {
            int attempts;
            if (mongo != null) {
                // +1 inside MongoDB: two wrong guesses at the same moment on two servers both count
                OtpCode after = mongo.findAndModify(
                        org.springframework.data.mongodb.core.query.Query.query(org.springframework.data.mongodb.core.query.Criteria.where("_id").is(id)),
                        new org.springframework.data.mongodb.core.query.Update().inc("attempts", 1),
                        org.springframework.data.mongodb.core.FindAndModifyOptions.options().returnNew(true), OtpCode.class);
                attempts = after == null ? MAX_ATTEMPTS : after.getAttempts();
            } else {
                c.setAttempts(c.getAttempts() + 1);
                codes.save(c);
                attempts = c.getAttempts();
            }
            int left = MAX_ATTEMPTS - attempts;
            throw ApiException.unauthorized(left > 0 ? "Wrong code. " + left + " tries left." : "Too many wrong tries. Ask for a new code.");
        }
        codes.delete(c);
    }
}

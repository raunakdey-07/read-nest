package com.readnest.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.util.Date;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@DisplayName("A3 · Login with email code & email verification (OTP, VER)")
class A3_EmailCodeTest extends ApiTestBase {

    @Autowired
    MongoTemplate mongo;

    private Res requestCode(String ip, String role, String email) {
        return postFrom(ip, "/api/auth/otp/request", map("role", role, "email", email));
    }

    private Res codeLogin(String role, String email, String code) {
        return post("/api/auth/otp/login", map("role", role, "email", email, "code", code), null);
    }

    /** Changes the saved code record of this email (to fake the passing of time). */
    private void changeCode(String email, Update u) {
        mongo.updateMulti(Query.query(Criteria.where("_id").regex(Pattern.quote(email.toLowerCase()))), u, "otp_codes");
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    @Test
    @DisplayName("TC-OTP-001 · Request a login code")
    void requestLoginCode() {
        Account s = newStudent();
        Res r = requestCode(newIp(), "CONSUMER", s.email());
        expectStatus(r, 200);
        assertEquals(10, r.body().path("expiresInMinutes").asInt());
        assertEquals(60, r.body().path("resendAfterSeconds").asInt());
        assertEquals(6, lastCodeSentTo(s.email()).length());
    }

    @Test
    @DisplayName("TC-OTP-002 · Log in with the correct code")
    void loginWithCode() {
        Account s = newStudent();
        expectStatus(requestCode(newIp(), "CONSUMER", s.email()), 200);
        Res r = codeLogin("CONSUMER", s.email(), lastCodeSentTo(s.email()));
        expectStatus(r, 200);
        assertFalse(r.body().path("token").asText().isEmpty());
    }

    @Test
    @DisplayName("TC-OTP-005 · Wrong code shows tries left")
    void wrongCode() {
        Account s = newStudent();
        expectStatus(requestCode(newIp(), "CONSUMER", s.email()), 200);
        String code = lastCodeSentTo(s.email());
        expectError(codeLogin("CONSUMER", s.email(), wrong(code)), 401, "Wrong code. 4 tries left.");
    }

    @Test
    @DisplayName("TC-OTP-006 · After 5 wrong codes even the right code stops working")
    void fiveWrongCodes() {
        Account s = newStudent();
        expectStatus(requestCode(newIp(), "CONSUMER", s.email()), 200);
        String code = lastCodeSentTo(s.email());
        for (int i = 0; i < 5; i++) expectStatus(codeLogin("CONSUMER", s.email(), wrong(code)), 401);
        Res r = codeLogin("CONSUMER", s.email(), code);
        expectStatus(r, 401);
        assertTrue(r.msg().contains("Too many wrong tries") || r.msg().contains("Wrong or expired"), r.msg());
    }

    @Test
    @DisplayName("TC-OTP-007 · Expired code is refused")
    void expiredCode() {
        Account s = newStudent();
        expectStatus(requestCode(newIp(), "CONSUMER", s.email()), 200);
        String code = lastCodeSentTo(s.email());
        changeCode(s.email(), new Update().set("expiresAt", new Date(System.currentTimeMillis() - 60_000)));
        Res r = codeLogin("CONSUMER", s.email(), code);
        expectStatus(r, 401);
        assertTrue(r.msg().contains("expired"), r.msg());
    }

    @Test
    @DisplayName("TC-OTP-008 · Asking again within 60 seconds is refused")
    void resendTooSoon() {
        Account s = newStudent();
        String ip = newIp();
        expectStatus(requestCode(ip, "CONSUMER", s.email()), 200);
        expectError(requestCode(ip, "CONSUMER", s.email()), 400, "Please wait");
    }

    @Test
    @DisplayName("TC-OTP-009 · After 60 seconds a new code is sent and the old one stops working")
    void resendAfterWait() {
        Account s = newStudent();
        String ip = newIp();
        expectStatus(requestCode(ip, "CONSUMER", s.email()), 200);
        String first = lastCodeSentTo(s.email());
        changeCode(s.email(), new Update().set("sentAt", System.currentTimeMillis() - 61_000));
        expectStatus(requestCode(ip, "CONSUMER", s.email()), 200);
        String second = lastCodeSentTo(s.email());
        if (!first.equals(second)) expectStatus(codeLogin("CONSUMER", s.email(), first), 401);
        expectStatus(codeLogin("CONSUMER", s.email(), second), 200);
    }

    @Test
    @DisplayName("TC-OTP-010 · 6th code within an hour is refused")
    void fivePerHour() {
        Account s = newStudent();
        String ip = newIp();
        for (int i = 0; i < 5; i++) {
            expectStatus(requestCode(ip, "CONSUMER", s.email()), 200);
            changeCode(s.email(), new Update().set("sentAt", System.currentTimeMillis() - 61_000));
        }
        expectError(requestCode(ip, "CONSUMER", s.email()), 400, "Too many codes requested");
    }

    @Test
    @DisplayName("TC-OTP-011 · Email with no account: same answer, nothing sent")
    void unknownEmail() {
        String email = uniqueEmail("ghost");
        Res r = requestCode(newIp(), "CONSUMER", email);
        expectStatus(r, 200);
        assertTrue(r.msg().contains("If an account exists"), r.msg());
        verify(emailSender, never()).send(org.mockito.ArgumentMatchers.eq(email), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-OTP-012 · Code must be exactly 6 digits")
    void sixDigits() {
        Account s = newStudent();
        expectError(codeLogin("CONSUMER", s.email(), "12345"), 400, "must be 6 digits");
        expectError(codeLogin("CONSUMER", s.email(), "12a456"), 400, "must be 6 digits");
    }

    @Test
    @DisplayName("TC-OTP-013 · A student's code cannot log into the owner app")
    void codeIsPerRole() {
        String email = uniqueEmail("tworoles");
        expectStatus(post("/api/auth/register", map("role", "CONSUMER", "name", "Two Roles", "email", email, "password", "Test@123"), null), 200);
        expectStatus(post("/api/auth/register", map("role", "LIBRARIAN", "name", "Two Roles", "email", email, "password", "Test@123"), null), 200);
        expectStatus(requestCode(newIp(), "CONSUMER", email), 200);
        expectStatus(codeLogin("LIBRARIAN", email, lastCodeSentTo(email)), 401);
    }

    @Test
    @DisplayName("TC-OTP-014 · A code works only once")
    void singleUse() {
        Account s = newStudent();
        expectStatus(requestCode(newIp(), "CONSUMER", s.email()), 200);
        String code = lastCodeSentTo(s.email());
        expectStatus(codeLogin("CONSUMER", s.email(), code), 200);
        expectError(codeLogin("CONSUMER", s.email(), code), 401, "Wrong or expired code");
    }

    @Test
    @DisplayName("TC-VER-002 · Verify email with a code")
    void verifyEmail() {
        Account s = newStudent();
        assertFalse(get("/api/me", s.token()).body().path("emailVerified").asBoolean());
        expectStatus(post("/api/me/verify-email", null, s.token()), 200);
        Res r = post("/api/me/verify-email/confirm", map("code", lastCodeSentTo(s.email())), s.token());
        expectStatus(r, 200);
        assertTrue(r.body().path("emailVerified").asBoolean());
    }

    @Test
    @DisplayName("TC-VER-003 · Verify with a wrong code keeps the email unverified")
    void verifyWrongCode() {
        Account o = newOwner();
        expectStatus(post("/api/me/verify-email", null, o.token()), 200);
        String code = lastCodeSentTo(o.email());
        expectStatus(post("/api/me/verify-email/confirm", map("code", wrong(code)), o.token()), 401);
        assertFalse(get("/api/me", o.token()).body().path("emailVerified").asBoolean());
    }

    @Test
    @DisplayName("TC-VER-004 · Logging in with an email code also verifies the email")
    void codeLoginVerifies() {
        Account s = newStudent();
        expectStatus(requestCode(newIp(), "CONSUMER", s.email()), 200);
        Res r = codeLogin("CONSUMER", s.email(), lastCodeSentTo(s.email()));
        expectStatus(r, 200);
        assertTrue(r.body().path("user").path("emailVerified").asBoolean());
    }
}

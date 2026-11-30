package com.readnest.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("C1 · Owner identity check, library & photos (KYC, OLB, MED)")
class C1_OwnerSetupTest extends ApiTestBase {

    private Res kyc(Account o, Map<String, String> fields, List<FilePart> files) {
        return multipart("/api/owner/kyc", fields, files, o.token());
    }

    private List<FilePart> allFiles() {
        return List.of(png("aadhaarFile"), png("panFile"), png("upiQrFile"));
    }

    private Map<String, String> fieldsWith(String key, String value) {
        Map<String, String> f = kycFields();
        if (value == null) f.remove(key);
        else f.put(key, value);
        return f;
    }

    // ---------------------------------------------------------------- KYC

    @Test
    @DisplayName("TC-KYC-001 · Submit identity documents")
    void submit() {
        Account o = newOwner();
        Res r = submitKyc(o);
        expectStatus(r, 200);
        assertEquals("SUBMITTED", r.body().path("status").asText());
        assertTrue(r.body().path("hasAadhaarFile").asBoolean());
        assertTrue(r.body().path("hasPanFile").asBoolean());
        assertTrue(r.body().path("hasUpiQr").asBoolean());
    }

    @Test
    @DisplayName("TC-KYC-002 · Consent not ticked")
    void noConsent() {
        expectError(kyc(newOwner(), fieldsWith("consent", "false"), allFiles()), 400, "accept how we use your documents");
    }

    @Test
    @DisplayName("TC-KYC-003 · Aadhaar must be 12 digits")
    void aadhaar11() {
        expectError(kyc(newOwner(), fieldsWith("aadhaarNumber", "12341234123"), allFiles()), 400, "Aadhaar number must be 12 digits");
    }

    @Test
    @DisplayName("TC-KYC-004 · Aadhaar empty")
    void aadhaarEmpty() {
        expectError(kyc(newOwner(), fieldsWith("aadhaarNumber", ""), allFiles()), 400, "Enter your Aadhaar number");
    }

    @Test
    @DisplayName("TC-KYC-005 · PAN format")
    void panFormat() {
        expectError(kyc(newOwner(), fieldsWith("panNumber", "ABCD1234F"), allFiles()), 400, "PAN must look like ABCDE1234F");
    }

    @Test
    @DisplayName("TC-KYC-005 · PAN in small letters is accepted (made upper case)")
    void panLower() {
        Res r = kyc(newOwner(), fieldsWith("panNumber", "abcde1234f"), allFiles());
        expectStatus(r, 200);
        assertEquals("ABCDE1234F", r.body().path("panNumber").asText());
    }

    @Test
    @DisplayName("TC-KYC-006 · UPI ID format")
    void upiFormat() {
        expectError(kyc(newOwner(), fieldsWith("upiId", "riya.okaxis"), allFiles()), 400, "UPI ID must look like name@okaxis");
    }

    @Test
    @DisplayName("TC-KYC-007 · Name missing")
    void nameMissing() {
        expectError(kyc(newOwner(), fieldsWith("fullName", " "), allFiles()), 400, "Enter your name exactly as on your ID");
    }

    @Test
    @DisplayName("TC-KYC-008 · File type not allowed")
    void badFileType() {
        List<FilePart> files = List.of(new FilePart("aadhaarFile", "aadhaar.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "fake".getBytes()),
                png("panFile"), png("upiQrFile"));
        expectError(kyc(newOwner(), kycFields(), files), 400, "Only JPG, PNG or WEBP");
    }

    @Test
    @DisplayName("TC-KYC-009 · PDF is allowed for ID documents")
    void pdfAllowed() {
        List<FilePart> files = List.of(new FilePart("aadhaarFile", "aadhaar.pdf", "application/pdf", "%PDF-1.4 test".getBytes()),
                png("panFile"), png("upiQrFile"));
        expectStatus(kyc(newOwner(), kycFields(), files), 200);
    }

    @Test
    @DisplayName("TC-KYC-010 · File over 5 MB is refused")
    void tooBig() {
        List<FilePart> files = List.of(new FilePart("aadhaarFile", "big.png", "image/png", new byte[6 * 1024 * 1024]),
                png("panFile"), png("upiQrFile"));
        try {
            Res r = kyc(newOwner(), kycFields(), files);
            expectStatusIn(r, 400, 413);
        } catch (java.io.UncheckedIOException closedEarly) {
            // the server refused the upload and closed the connection before reading all of it: also a refusal
        }
    }

    @Test
    @DisplayName("TC-KYC-011 · Missing file (no UPI QR)")
    void missingFile() {
        Res r = kyc(newOwner(), kycFields(), List.of(png("aadhaarFile"), png("panFile")));
        expectStatus(r, 400);
    }

    @Test
    @DisplayName("TC-KYC-012 · Only the last 4 Aadhaar digits are shown")
    void aadhaarMasked() {
        Account o = newOwner();
        expectStatus(submitKyc(o), 200);
        Res mine = get("/api/owner/kyc", o.token());
        String masked = mine.body().path("aadhaarMasked").asText();
        assertTrue(masked.endsWith("1234"), masked);
        assertFalse(mine.raw().contains("123412341234"), "full Aadhaar never returned");
        assertFalse(get("/api/admin/kyc/" + o.id(), adminToken()).raw().contains("123412341234"));
    }

    @Test
    @DisplayName("TC-KYC-013 · ID images are deleted after verification (UPI QR kept)")
    void filesDeleted() {
        Account o = newOwner();
        expectStatus(submitKyc(o), 200);
        expectStatus(get("/api/files/kyc/" + o.id() + "/aadhaar", adminToken()), 200);
        Res v = post("/api/admin/kyc/" + o.id() + "/verify", null, adminToken());
        expectStatus(v, 200);
        assertEquals("VERIFIED", v.body().path("status").asText());
        assertTrue(v.body().path("idFilesDeleted").asBoolean());
        expectStatus(get("/api/files/kyc/" + o.id() + "/aadhaar", adminToken()), 404);
        expectStatus(get("/api/files/kyc/" + o.id() + "/upi", adminToken()), 200);
    }

    @Test
    @DisplayName("TC-KYC-014 · Re-submit after rejection")
    void resubmit() {
        Account o = newOwner();
        expectStatus(submitKyc(o), 200);
        Res rej = post("/api/admin/kyc/" + o.id() + "/reject", map("reason", "PAN photo blurred"), adminToken());
        expectStatus(rej, 200);
        Res mine = get("/api/owner/kyc", o.token());
        assertEquals("REJECTED", mine.body().path("status").asText());
        assertEquals("PAN photo blurred", mine.body().path("rejectReason").asText());
        Res again = submitKyc(o);
        expectStatus(again, 200);
        assertEquals("SUBMITTED", again.body().path("status").asText());
    }

    @Test
    @DisplayName("TC-KYC-015 · Another owner cannot open my documents")
    void othersDocuments() {
        Account a = newOwner(), b = newOwner();
        expectStatus(submitKyc(a), 200);
        expectError(get("/api/files/kyc/" + a.id() + "/aadhaar", b.token()), 403, "You can't view these documents");
        expectStatus(get("/api/files/kyc/" + a.id() + "/aadhaar", a.token()), 200);
    }

    @Test
    @DisplayName("TC-KYC-016 · Consent version is saved")
    void consentVersion() {
        Account o = newOwner();
        Res r = submitKyc(o);
        assertFalse(r.body().path("consentVersion").asText().isEmpty());
    }

    // ---------------------------------------------------------------- library

    @Test
    @DisplayName("TC-OLB-001 · Add library before KYC is refused")
    void libraryBeforeKyc() {
        expectError(post("/api/owner/libraries", libraryBody("Too Early " + RUN), newOwner().token()), 400, "First submit your identity verification");
    }

    @Test
    @DisplayName("TC-OLB-002 · Add library: saved as PENDING and hidden from students")
    void addLibrary() {
        OwnerLib ol = newPendingLibrary("New Library " + RUN);
        Res mine = get("/api/owner/libraries", ol.owner().token());
        assertEquals("PENDING", mine.body().get(0).path("status").asText());
        expectStatus(get("/api/libraries/" + ol.libraryId(), null), 404);
    }

    @Test
    @DisplayName("TC-OLB-003 · Second library is refused")
    void secondLibrary() {
        OwnerLib ol = newPendingLibrary("First Only " + RUN);
        expectError(post("/api/owner/libraries", libraryBody("Second " + RUN), ol.owner().token()), 409, "You already have a library");
    }

    private Res createWith(String key, Object value) {
        Account o = newOwner();
        expectStatus(submitKyc(o), 200);
        Map<String, Object> body = libraryBody("Validation " + RUN);
        body.put(key, value);
        return post("/api/owner/libraries", body, o.token());
    }

    @Test
    @DisplayName("TC-OLB-004 · Name empty or over 80 characters")
    void nameRules() {
        expectStatus(createWith("name", ""), 400);
        expectStatus(createWith("name", "L".repeat(81)), 400);
    }

    @Test
    @DisplayName("TC-OLB-005 · Price per hour must be 1-5000")
    void priceRules() {
        expectStatus(createWith("pricePerHour", 0), 400);
        expectStatus(createWith("pricePerHour", 5001), 400);
    }

    @Test
    @DisplayName("TC-OLB-006 · Price Rs 1 and Rs 5000 are accepted")
    void priceEdges() {
        expectStatus(createWith("pricePerHour", 1), 200);
        expectStatus(createWith("pricePerHour", 5000), 200);
    }

    @Test
    @DisplayName("TC-OLB-007 · Map location is required")
    void locationRequired() {
        expectStatus(createWith("lat", null), 400);
    }

    @Test
    @DisplayName("TC-OLB-008 / TC-OLB-009 · Week discount max 60%, month max 70%")
    void discountRules() {
        expectStatus(createWith("weekDiscount", 61), 400);
        expectStatus(createWith("monthDiscount", 71), 400);
    }

    @Test
    @DisplayName("TC-OLB-010 · Tour link must start with http(s)://")
    void tourUrl() {
        Res r = createWith("tourUrl", "www.tour.com");
        expectError(r, 400, "must start with http:// or https://");
    }

    @Test
    @DisplayName("TC-OLB-011 · Edit an approved library: stays approved, students see the change")
    void editApproved() {
        OwnerLib ol = newApprovedLibrary("Edit Me " + RUN);
        Map<String, Object> body = libraryBody("Edit Me " + RUN);
        body.put("pricePerHour", 55);
        Res r = put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token());
        expectStatus(r, 200);
        assertEquals("APPROVED", r.body().path("status").asText());
        assertEquals(55, get("/api/libraries/" + ol.libraryId(), null).body().path("pricePerHour").asInt());
    }

    @Test
    @DisplayName("TC-OLB-012 · Editing a rejected library sends it back for review")
    void editRejected() {
        OwnerLib ol = newPendingLibrary("Rejected Edit " + RUN);
        expectStatus(post("/api/admin/libraries/" + ol.libraryId() + "/reject", map("reason", "Photos missing"), adminToken()), 200);
        Res r = put("/api/owner/libraries/" + ol.libraryId(), libraryBody("Rejected Edit " + RUN), ol.owner().token());
        expectStatus(r, 200);
        assertEquals("PENDING", r.body().path("status").asText());
        assertTrue(r.body().path("rejectReason").isNull() || r.body().path("rejectReason").asText().isEmpty());
    }

    @Test
    @DisplayName("TC-OLB-013 · Editing another owner's library is refused")
    void editOthers() {
        OwnerLib a = newPendingLibrary("Owner A " + RUN);
        OwnerLib b = newPendingLibrary("Owner B " + RUN);
        Res r = put("/api/owner/libraries/" + a.libraryId(), libraryBody("Hijack"), b.owner().token());
        expectStatusIn(r, 403, 404);
    }

    // ---------------------------------------------------------------- photos

    private Res upload(OwnerLib ol, String kind, FilePart file) {
        Map<String, String> f = Map.of("kind", kind);
        return multipart("/api/owner/libraries/" + ol.libraryId() + "/media", f, List.of(file), ol.owner().token());
    }

    private FilePart photo() {
        return new FilePart("file", "room.png", "image/png", PNG);
    }

    @Test
    @DisplayName("TC-MED-001 · Upload photos: students see them")
    void uploadPhoto() {
        OwnerLib ol = newApprovedLibrary("Photos " + RUN);
        Res r = upload(ol, "PHOTO", photo());
        expectStatus(r, 200);
        String url = r.body().path("url").asText();
        assertTrue(get("/api/libraries/" + ol.libraryId(), null).raw().contains(url));
        expectStatus(get(url.startsWith("/") ? url : "/" + url, null), 200);
    }

    @Test
    @DisplayName("TC-MED-002 · At most 12 photos")
    void photoLimit() {
        OwnerLib ol = newPendingLibrary("Photo Limit " + RUN);
        for (int i = 0; i < 12; i++) expectStatus(upload(ol, "PHOTO", photo()), 200);
        expectError(upload(ol, "PHOTO", photo()), 400, "Maximum 12 photos");
    }

    @Test
    @DisplayName("TC-MED-003 / TC-MED-004 · 360 images: at most 3")
    void tourLimit() {
        OwnerLib ol = newPendingLibrary("Tour Limit " + RUN);
        for (int i = 0; i < 3; i++) expectStatus(upload(ol, "TOUR_360", photo()), 200);
        expectError(upload(ol, "TOUR_360", photo()), 400, "Maximum 3");
    }

    @Test
    @DisplayName("TC-MED-005 · PDF as a photo is refused")
    void photoPdf() {
        OwnerLib ol = newPendingLibrary("Photo PDF " + RUN);
        expectError(upload(ol, "PHOTO", new FilePart("file", "x.pdf", "application/pdf", "%PDF".getBytes())), 400, "Only JPG, PNG or WEBP images are allowed");
    }

    @Test
    @DisplayName("TC-MED-006 · Delete a photo")
    void deletePhoto() {
        OwnerLib ol = newPendingLibrary("Photo Delete " + RUN);
        long id = upload(ol, "PHOTO", photo()).id();
        expectStatus(delete("/api/owner/media/" + id, ol.owner().token()), 200);
        assertEquals(0, get("/api/owner/libraries/" + ol.libraryId(), ol.owner().token()).body().path("media").size());
    }

    @Test
    @DisplayName("TC-MED-007 · Deleting another owner's photo is refused")
    void deleteOthersPhoto() {
        OwnerLib a = newPendingLibrary("Photo A " + RUN);
        OwnerLib b = newPendingLibrary("Photo B " + RUN);
        long id = upload(a, "PHOTO", photo()).id();
        expectStatusIn(delete("/api/owner/media/" + id, b.owner().token()), 403, 404);
    }

    @Test
    @DisplayName("TC-MED-008 · Dangerous file name is replaced by a safe one")
    void safeName() {
        OwnerLib ol = newPendingLibrary("Photo Name " + RUN);
        Res r = upload(ol, "PHOTO", new FilePart("file", "<img src=x onerror=alert(1)>.png", "image/png", PNG));
        expectStatus(r, 200);
        assertFalse(r.body().path("url").asText().contains("<"), r.raw());
    }

    @Test
    @DisplayName("TC-SEC-015 · Path tricks cannot read files outside uploads")
    void pathTraversal() {
        List<Integer> codes = new ArrayList<>();
        codes.add(get("/api/media/..%2F..%2Fapplication.properties", null).status());
        codes.add(get("/api/media/..%5Creadnest-test.db", null).status());
        for (int c : codes) assertTrue(c == 400 || c == 404, "got " + codes);
    }
}

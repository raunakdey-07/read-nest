package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("D1 · Admin: approvals, users, money, risk, reports (ADH, APR, USR, MNY, RSK, RNK, RPT)")
class D1_AdminTest extends ApiTestBase {

    // ---------------------------------------------------------------- home

    @Test
    @DisplayName("TC-ADH-001 · Admin home stats and analytics")
    void stats() {
        expectStatus(get("/api/admin/stats", adminToken()), 200);
        expectStatus(get("/api/admin/analytics", adminToken()), 200);
    }

    // ---------------------------------------------------------------- approvals

    @Test
    @DisplayName("TC-APR-001 · Pending list shows new libraries")
    void pendingList() {
        OwnerLib ol = newPendingLibrary("Pending List " + RUN);
        Res r = get("/api/admin/libraries?status=PENDING", adminToken());
        expectStatus(r, 200);
        boolean found = false;
        for (JsonNode l : r.body()) if (l.path("id").asLong() == ol.libraryId()) found = true;
        assertTrue(found);
    }

    @Test
    @DisplayName("TC-APR-002 · Admin can open owner documents")
    void viewDocuments() {
        OwnerLib ol = newPendingLibrary("Docs " + RUN);
        Res k = get("/api/admin/kyc/" + ol.owner().id(), adminToken());
        expectStatus(k, 200);
        assertEquals("SUBMITTED", k.body().path("status").asText());
        expectStatus(get("/api/files/kyc/" + ol.owner().id() + "/pan", adminToken()), 200);
    }

    @Test
    @DisplayName("TC-APR-004 · Reject KYC with a reason")
    void rejectKyc() {
        OwnerLib ol = newPendingLibrary("KYC Reject " + RUN);
        Res r = post("/api/admin/kyc/" + ol.owner().id() + "/reject", map("reason", "PAN photo blurred"), adminToken());
        expectStatus(r, 200);
        assertEquals("REJECTED", r.body().path("status").asText());
        assertTrue(get("/api/notifications", ol.owner().token()).raw().contains("rejected"));
    }

    @Test
    @DisplayName("TC-APR-005 · Approve a library: students can find it")
    void approve() {
        OwnerLib ol = newApprovedLibrary("Approve Me " + RUN);
        expectStatus(get("/api/libraries/" + ol.libraryId(), null), 200);
        assertEquals("APPROVED", get("/api/owner/libraries", ol.owner().token()).body().get(0).path("status").asText());
    }

    @Test
    @DisplayName("TC-APR-006 · Approve when the owner's documents were rejected is refused")
    void approveRejectedKyc() {
        OwnerLib ol = newPendingLibrary("Approve Bad KYC " + RUN);
        expectStatus(post("/api/owner/libraries/" + ol.libraryId() + "/seats/generate",
                map("rowStart", "A", "rows", 1, "cols", 3, "type", "STANDARD", "priceMultiplier", 1.0, "zone", "Hall"), ol.owner().token()), 200);
        expectStatus(post("/api/admin/kyc/" + ol.owner().id() + "/reject", map("reason", "Blurred"), adminToken()), 200);
        expectError(post("/api/admin/libraries/" + ol.libraryId() + "/approve", null, adminToken()), 400, "missing or were rejected");
    }

    @Test
    @DisplayName("TC-APR-007 · Reject a library with a reason")
    void rejectLibrary() {
        OwnerLib ol = newPendingLibrary("Reject Lib " + RUN);
        Res r = post("/api/admin/libraries/" + ol.libraryId() + "/reject", map("reason", "Photos missing"), adminToken());
        expectStatus(r, 200);
        assertEquals("REJECTED", r.body().path("status").asText());
        assertEquals("Photos missing", get("/api/owner/libraries", ol.owner().token()).body().get(0).path("rejectReason").asText());
    }

    @Test
    @DisplayName("TC-APR-008 / TC-APR-009 · Suspend hides a library; approving again brings it back")
    void suspendAndBack() {
        OwnerLib ol = newApprovedLibrary("Suspend " + RUN);
        expectStatus(post("/api/admin/libraries/" + ol.libraryId() + "/suspend", null, adminToken()), 200);
        expectStatus(get("/api/libraries/" + ol.libraryId(), null), 404);
        expectStatus(post("/api/admin/libraries/" + ol.libraryId() + "/approve", null, adminToken()), 200);
        expectStatus(get("/api/libraries/" + ol.libraryId(), null), 200);
    }

    @Test
    @DisplayName("TC-APR-010 / TC-APR-011 · Commission for one library (max 40%)")
    void libraryCommission() {
        OwnerLib ol = newApprovedLibrary("Commission " + RUN);
        Res r = patch("/api/admin/libraries/" + ol.libraryId() + "/commission", map("percent", 8), adminToken());
        expectStatus(r, 200);
        assertEquals(8, r.body().path("commissionPercent").asInt());
        expectError(patch("/api/admin/libraries/" + ol.libraryId() + "/commission", map("percent", 41), adminToken()), 400, "Commission must be 0-40%");
    }

    @Test
    @DisplayName("TC-APR-012 · Boost a library")
    void boost() {
        OwnerLib ol = newApprovedLibrary("Boost " + RUN);
        Res r = patch("/api/admin/libraries/" + ol.libraryId() + "/boost", map("boost", 1), adminToken());
        expectStatus(r, 200);
        assertTrue(r.body().path("boost").asInt() > 0);
    }

    @Test
    @DisplayName("TC-APR-013 · Owner who never submitted documents")
    void noDocuments() {
        Account o = newOwner();
        expectStatusIn(get("/api/admin/kyc/" + o.id(), adminToken()), 200, 404);
        expectStatus(get("/api/files/kyc/" + o.id() + "/aadhaar", adminToken()), 404);
    }

    // ---------------------------------------------------------------- users

    @Test
    @DisplayName("TC-USR-001 · User list has students (MongoDB) and staff (SQLite)")
    void userList() {
        Account s = newStudent();
        Account o = newOwner();
        Res r = get("/api/admin/users", adminToken());
        expectStatus(r, 200);
        assertTrue(r.raw().contains(s.email()) && r.raw().contains(o.email()));
        assertTrue(r.raw().contains("MongoDB") && r.raw().contains("SQLite"));
    }

    @Test
    @DisplayName("TC-USR-003 / TC-USR-004 · Block and unblock a student")
    void blockUnblock() {
        Account s = newStudent();
        expectStatus(patch("/api/admin/users/CONSUMER/" + s.id() + "/active", map("active", false), adminToken()), 200);
        expectError(post("/api/auth/login", map("role", "CONSUMER", "email", s.email(), "password", s.password()), null), 403, "blocked");
        expectStatus(patch("/api/admin/users/CONSUMER/" + s.id() + "/active", map("active", true), adminToken()), 200);
        expectStatus(post("/api/auth/login", map("role", "CONSUMER", "email", s.email(), "password", s.password()), null), 200);
    }

    @Test
    @DisplayName("TC-USR-005 · Block an owner")
    void blockOwner() {
        Account o = newOwner();
        expectStatus(patch("/api/admin/users/LIBRARIAN/" + o.id() + "/active", map("active", false), adminToken()), 200);
        expectStatus(post("/api/auth/login", map("role", "LIBRARIAN", "email", o.email(), "password", o.password()), null), 403);
    }

    @Test
    @DisplayName("TC-USR-006 · Admins cannot be blocked")
    void blockAdmin() {
        Account a = register("ADMIN", "Second Admin");
        expectError(patch("/api/admin/users/ADMIN/" + a.id() + "/active", map("active", false), adminToken()), 400, "Admins can't be blocked");
    }

    // ---------------------------------------------------------------- money

    @Test
    @DisplayName("TC-MNY-001 / TC-MNY-002 / TC-MNY-003 · Platform commission and cashback limits")
    void settings() {
        JsonNode before = get("/api/admin/settings", adminToken()).body();
        int c = before.path("commissionPercent").asInt(), w = before.path("walletCashbackPercent").asInt();
        try {
            Res ok = put("/api/admin/settings", map("commissionPercent", 12, "walletCashbackPercent", 3), adminToken());
            expectStatus(ok, 200);
            assertEquals(12, ok.body().path("commissionPercent").asInt());
            expectError(put("/api/admin/settings", map("commissionPercent", 12, "walletCashbackPercent", 11), adminToken()), 400, "Cashback must be 0-10%");
            expectError(put("/api/admin/settings", map("commissionPercent", 41, "walletCashbackPercent", 0), adminToken()), 400, "Commission must be 0-40%");
        } finally {
            put("/api/admin/settings", map("commissionPercent", c, "walletCashbackPercent", w), adminToken());
        }
    }

    @Test
    @DisplayName("TC-MNY-004 · Transactions list shows paid bookings")
    void transactions() {
        Account s = newStudent();
        topUp(s, 500);
        JsonNode b = bookAnywhere(s, "WALLET");
        Res r = get("/api/admin/transactions", adminToken());
        expectStatus(r, 200);
        assertTrue(r.raw().contains(b.path("code").asText()));
    }

    @Test
    @DisplayName("TC-MNY-005 / TC-MNY-006 / TC-MNY-007 · Refund due, mark sent, not twice")
    void refunds() {
        OwnerLib ol = newApprovedLibrary("Refunds " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", "UPI_QR");
        expectStatus(post("/api/owner/bookings/" + b.path("code").asText() + "/mark-paid", null, ol.owner().token()), 200);
        expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token()), 200);
        assertTrue(get("/api/admin/refunds", adminToken()).raw().contains(b.path("code").asText()), "refund is due");
        expectStatus(post("/api/admin/refunds/" + b.path("id").asLong() + "/done", null, adminToken()), 200);
        expectError(post("/api/admin/refunds/" + b.path("id").asLong() + "/done", null, adminToken()), 400, "Already refunded");
    }

    @Test
    @DisplayName("TC-MNY-008 · Booking with nothing to refund")
    void noRefundDue() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, "PAY_AT_LIBRARY");
        expectError(post("/api/admin/refunds/" + b.path("id").asLong() + "/done", null, adminToken()), 400, "no refund due");
    }

    // ---------------------------------------------------------------- risk

    @Test
    @DisplayName("TC-RSK-001 / TC-RSK-007 · Many cancellations raise an alert; admin marks it handled")
    void cancellationAlert() {
        Account s = register("CONSUMER", "Cancel Heavy " + RUN.substring(0, 4));
        for (int i = 0; i < 3; i++) {
            JsonNode b = bookAnywhere(s, null);
            expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token()), 200);
        }
        Res alerts = get("/api/admin/alerts", adminToken());
        expectStatus(alerts, 200);
        JsonNode mine = null;
        for (JsonNode a : alerts.body()) if (a.path("title").asText().contains("Cancel Heavy " + RUN.substring(0, 4))) mine = a;
        assertTrue(mine != null, "alert raised: " + alerts.raw());
        expectStatus(post("/api/admin/alerts/action", map("key", mine.path("key").asText(), "note", "Called the student"), adminToken()), 200);
        boolean actioned = false;
        for (JsonNode a : get("/api/admin/alerts", adminToken()).body()) {
            if (a.path("key").asText().equals(mine.path("key").asText())) actioned = a.path("actioned").asBoolean();
        }
        assertTrue(actioned);
    }

    @Test
    @DisplayName("TC-RSK-003 · Seat hoarding (3 seats on one date) raises a HIGH alert")
    void hoarding() {
        Account s = register("CONSUMER", "Hoarder " + RUN.substring(0, 4));
        long lib = sampleLibrary(READING_ROOM).path("id").asLong();
        String d = nextDate();
        for (int i = 0; i < 3; i++) book(s, lib, freeSeat(lib, d, "MORNING", "STANDARD"), d, "MORNING", null);
        boolean found = false;
        for (JsonNode a : get("/api/admin/alerts", adminToken()).body()) {
            if (a.path("title").asText().contains("Hoarder " + RUN.substring(0, 4))) {
                found = true;
                assertEquals("HIGH", a.path("severity").asText());
            }
        }
        assertTrue(found);
    }

    // ---------------------------------------------------------------- ranking & reports

    @Test
    @DisplayName("TC-RNK-001 · Ranking list")
    void ranking() {
        Res r = get("/api/admin/ranking", adminToken());
        expectStatus(r, 200);
        assertTrue(r.body().size() >= 3);
    }

    @Test
    @DisplayName("TC-RPT-001 / TC-RPT-002 · CSV reports download")
    void reports() {
        for (String type : new String[]{"bookings", "transactions", "libraries", "users"}) {
            Res r = get("/api/admin/reports/" + type, adminToken());
            expectStatus(r, 200);
            assertTrue(r.headers().firstValue("Content-Type").orElse("").contains("csv"), type + " is CSV");
            assertTrue(r.raw().contains(","), type + " has columns");
        }
    }

    @Test
    @DisplayName("TC-RPT-003 · Unknown report")
    void unknownReport() {
        expectError(get("/api/admin/reports/xyz", adminToken()), 404, "Unknown report xyz");
    }

    @Test
    @DisplayName("TC-RPT-004 · Non-admin cannot download reports")
    void reportsForbidden() {
        expectStatus(get("/api/admin/reports/users", newStudent().token()), 403);
        expectStatus(get("/api/admin/reports/users", newOwner().token()), 403);
    }

    @Test
    @DisplayName("TC-ADH-002 · Stats count the libraries")
    void statsCount() {
        Res r = get("/api/admin/stats", adminToken());
        expectStatus(r, 200);
        assertFalse(r.raw().isBlank());
    }
}

package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("B7 · Study mode, notifications & help tickets (STD, NOT, HLP, ASP)")
class B7_StudyNotifySupportTest extends ApiTestBase {

    // ---------------------------------------------------------------- study

    @Test
    @DisplayName("TC-STD-001 · Study page data for a new student")
    void studyPage() {
        Res r = get("/api/consumer/study", newStudent().token());
        expectStatus(r, 200);
        assertEquals(0, r.body().path("todayMinutes").asInt());
        assertEquals(7, r.body().path("week").size(), "7 days in the weekly chart");
        assertTrue(r.body().path("achievements").size() > 0);
    }

    @Test
    @DisplayName("TC-STD-002 · Log a session: today's total goes up")
    void logSession() {
        Account s = newStudent();
        Res r = post("/api/consumer/study/sessions", map("minutes", 25, "label", "Physics"), s.token());
        expectStatus(r, 200);
        assertEquals(25, r.body().path("todayMinutes").asInt());
        assertEquals(1, r.body().path("totalSessions").asInt());
        assertTrue(r.raw().contains("Physics"));
    }

    @Test
    @DisplayName("TC-STD-005 · Session must be 1 to 600 minutes")
    void sessionLimits() {
        Account s = newStudent();
        expectError(post("/api/consumer/study/sessions", map("minutes", 0, "label", "x"), s.token()), 400, "1 to 600 minutes");
        expectError(post("/api/consumer/study/sessions", map("minutes", 601, "label", "x"), s.token()), 400, "1 to 600 minutes");
        expectStatus(post("/api/consumer/study/sessions", map("minutes", 600, "label", "x"), s.token()), 200);
    }

    @Test
    @DisplayName("TC-STD-006 · Set the daily goal")
    void setGoal() {
        Account s = newStudent();
        Res r = put("/api/consumer/study/goal", map("minutes", 180), s.token());
        expectStatus(r, 200);
        assertEquals(180, r.body().path("goalMinutes").asInt());
    }

    @Test
    @DisplayName("TC-STD-007 · Goal must be 15 minutes to 16 hours")
    void goalLimits() {
        Account s = newStudent();
        expectError(put("/api/consumer/study/goal", map("minutes", 10), s.token()), 400, "15 minutes to 16 hours");
        expectError(put("/api/consumer/study/goal", map("minutes", 1000), s.token()), 400, "15 minutes to 16 hours");
    }

    @Test
    @DisplayName("TC-STD-008 · Studying today starts a streak")
    void streak() {
        Account s = newStudent();
        Res r = post("/api/consumer/study/sessions", map("minutes", 30, "label", "Maths"), s.token());
        assertTrue(r.body().path("streakDays").asInt() >= 1);
    }

    // ---------------------------------------------------------------- notifications

    @Test
    @DisplayName("TC-NOT-001 / TC-NOT-002 · Booking sends notifications to the student and the owner")
    void bookingNotifies() {
        OwnerLib ol = newApprovedLibrary("Notify " + RUN);
        Account s = newStudent();
        book(s, ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", null);
        assertTrue(get("/api/notifications/unread-count", s.token()).body().path("count").asLong() >= 1);
        Res list = get("/api/notifications", s.token());
        expectStatus(list, 200);
        assertTrue(list.raw().contains("Booking confirmed"), list.raw());
        assertTrue(get("/api/notifications", ol.owner().token()).raw().contains("New booking"));
    }

    @Test
    @DisplayName("TC-NOT-003 · Mark all as read")
    void readAll() {
        Account s = newStudent();
        bookAnywhere(s, null);
        expectStatus(post("/api/notifications/read-all", null, s.token()), 200);
        assertEquals(0, get("/api/notifications/unread-count", s.token()).body().path("count").asLong());
    }

    @Test
    @DisplayName("TC-NOT-005 · Only your own notifications")
    void onlyMine() {
        Account a = newStudent(), b = newStudent();
        bookAnywhere(a, null);
        assertEquals(0, get("/api/notifications", b.token()).body().size());
    }

    // ---------------------------------------------------------------- support

    private Res ticket(Account s, String subject, String bookingCode) {
        return post("/api/consumer/tickets", map("category", "LIBRARY", "subject", subject, "text", "The AC is not working",
                "bookingCode", bookingCode), s.token());
    }

    @Test
    @DisplayName("TC-HLP-002 · Raise a ticket (admin sees it)")
    void raiseTicket() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        Res r = ticket(s, "AC not working " + RUN, b.path("code").asText());
        expectStatus(r, 200);
        assertEquals("OPEN", r.body().path("status").asText());
        assertTrue(get("/api/admin/tickets", adminToken()).raw().contains("AC not working " + RUN));
    }

    @Test
    @DisplayName("TC-HLP-003 · Ticket with an empty subject is refused")
    void emptySubject() {
        expectStatus(ticket(newStudent(), "", null), 400);
    }

    @Test
    @DisplayName("TC-HLP-004 · Subject over 120 characters is refused")
    void longSubject() {
        expectStatus(ticket(newStudent(), "s".repeat(121), null), 400);
    }

    @Test
    @DisplayName("TC-HLP-005 · Booking code that is not yours is refused")
    void wrongBookingCode() {
        expectError(ticket(newStudent(), "Refund", "RNXXXXXX"), 400, "not one of your bookings");
    }

    @Test
    @DisplayName("TC-HLP-006 / TC-HLP-007 · Reply on a ticket; empty reply refused")
    void replies() {
        Account s = newStudent();
        String id = ticket(s, "Wi-Fi slow", null).body().path("id").asText();
        Res r = post("/api/consumer/tickets/" + id + "/messages", map("text", "Still slow today"), s.token());
        expectStatus(r, 200);
        assertTrue(r.raw().contains("Still slow today"));
        expectError(post("/api/consumer/tickets/" + id + "/messages", map("text", ""), s.token()), 400, "Write a message");
    }

    @Test
    @DisplayName("TC-HLP-008 / TC-ASP-002 · Admin reply and status are visible to the student")
    void adminReply() {
        Account s = newStudent();
        String id = ticket(s, "Refund please", null).body().path("id").asText();
        expectStatus(post("/api/admin/tickets/" + id + "/reply", map("text", "Refund sent", "status", "RESOLVED"), adminToken()), 200);
        Res mine = get("/api/consumer/tickets", s.token());
        assertTrue(mine.raw().contains("Refund sent"));
        assertTrue(mine.raw().contains("RESOLVED"));
    }

    @Test
    @DisplayName("TC-ASP-001 · Admin sees all tickets")
    void adminList() {
        Account s = newStudent();
        ticket(s, "Listing check " + RUN, null);
        Res all = get("/api/admin/tickets", adminToken());
        expectStatus(all, 200);
        assertTrue(all.raw().contains("Listing check " + RUN));
    }

    @Test
    @DisplayName("TC-HLP-002 · A student only sees their own tickets")
    void ownTicketsOnly() {
        Account a = newStudent(), b = newStudent();
        ticket(a, "Private " + RUN, null);
        assertFalse(get("/api/consumer/tickets", b.token()).raw().contains("Private " + RUN));
    }
}

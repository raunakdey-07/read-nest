package com.readnest.support;

import com.readnest.booking.BookingRepository;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.library.LibraryRepository;
import com.readnest.notification.NotificationService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/** Help centre: students raise tickets, admins reply and resolve them. */
@Service
public class SupportService {

    public static final Set<String> CATEGORIES = Set.of("BOOKING", "PAYMENT", "REFUND", "LIBRARY", "APP", "OTHER");
    public static final Set<String> STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED");

    public record TicketRequest(String category, @NotBlank @Size(max = 120) String subject,
                                @NotBlank @Size(max = 2000) String text, String bookingCode) {}

    public record ReplyRequest(@Size(max = 2000) String text, String status) {}

    private final ComplaintRepository repo;
    private final BookingRepository bookings;
    private final LibraryRepository libraries;
    private final NotificationService notify;

    public SupportService(ComplaintRepository repo, BookingRepository bookings, LibraryRepository libraries,
                          NotificationService notify) {
        this.repo = repo;
        this.bookings = bookings;
        this.libraries = libraries;
        this.notify = notify;
    }

    public List<Complaint> mine(AuthUser me) {
        return repo.findByConsumerIdOrderByUpdatedAtDesc(me.id());
    }

    public Complaint create(AuthUser me, TicketRequest r) {
        Complaint c = new Complaint();
        c.setConsumerId(me.id());
        c.setConsumerName(me.name());
        c.setConsumerEmail(me.email());
        c.setCategory(r.category() != null && CATEGORIES.contains(r.category()) ? r.category() : "OTHER");
        c.setSubject(r.subject().trim());
        // if a booking code is given, it must be one of this student's bookings; we copy the library name
        if (r.bookingCode() != null && !r.bookingCode().isBlank()) {
            var b = bookings.findByCode(r.bookingCode().trim().toUpperCase())
                    .filter(x -> x.getConsumerId().equals(me.id()))
                    .orElseThrow(() -> ApiException.badRequest("That booking code is not one of your bookings"));
            c.setBookingCode(b.getCode());
            c.setLibraryId(b.getLibraryId());
            libraries.findById(b.getLibraryId()).ifPresent(l -> c.setLibraryName(l.getName()));
        }
        c.getMessages().add(new Complaint.Message("CONSUMER", me.name(), r.text().trim(), System.currentTimeMillis()));
        Complaint saved = repo.save(c);
        notify.toAdmins("New support ticket", me.name() + ": " + saved.getSubject(), "/a/support");
        return saved;
    }

    /** Student adds a follow-up message to their own ticket (re-opens it if resolved). */
    public Complaint followUp(AuthUser me, String id, String text) {
        Complaint c = repo.findById(id).filter(x -> x.getConsumerId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Ticket not found"));
        if (text == null || text.isBlank()) throw ApiException.badRequest("Write a message");
        c.getMessages().add(new Complaint.Message("CONSUMER", me.name(), text.trim(), System.currentTimeMillis()));
        c.setStatus("OPEN");
        c.setUpdatedAt(System.currentTimeMillis());
        Complaint saved = repo.save(c);
        notify.toAdmins("Ticket updated", me.name() + ": " + saved.getSubject(), "/a/support");
        return saved;
    }

    // ---------- admin ----------

    public List<Complaint> all(String status) {
        return status == null || status.isBlank() ? repo.findAllByOrderByUpdatedAtDesc() : repo.findByStatusOrderByUpdatedAtDesc(status);
    }

    public long openCount() {
        return repo.countByStatusNot("RESOLVED");
    }

    public Complaint reply(AuthUser admin, String id, ReplyRequest r) {
        Complaint c = repo.findById(id).orElseThrow(() -> ApiException.notFound("Ticket not found"));
        boolean hasText = r.text() != null && !r.text().isBlank();
        if (hasText) {
            c.getMessages().add(new Complaint.Message("ADMIN", "ReadNest support", r.text().trim(), System.currentTimeMillis()));
        }
        if (r.status() != null && STATUSES.contains(r.status())) c.setStatus(r.status());
        else if (hasText && c.getStatus().equals("OPEN")) c.setStatus("IN_PROGRESS");
        c.setUpdatedAt(System.currentTimeMillis());
        Complaint saved = repo.save(c);
        notify.toConsumer(c.getConsumerId(),
                "RESOLVED".equals(saved.getStatus()) ? "Your ticket was resolved" : "Support replied to your ticket",
                saved.getSubject(), "/c/help");
        return saved;
    }
}

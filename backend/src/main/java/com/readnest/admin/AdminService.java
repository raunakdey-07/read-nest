package com.readnest.admin;

import com.readnest.admin.AdminDtos.*;
import com.readnest.booking.*;
import com.readnest.common.ApiException;
import com.readnest.common.Role;
import com.readnest.consumer.Consumer;
import com.readnest.consumer.ConsumerRepository;
import com.readnest.library.*;
import com.readnest.review.ReviewDtos.RatingStats;
import com.readnest.review.ReviewService;
import com.readnest.support.ComplaintRepository;
import com.readnest.staff.StaffRepository;
import com.readnest.staff.StaffUser;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Admin features + the librarian dashboard numbers. Reads from BOTH databases. */
@Service
public class AdminService {

    private final ConsumerRepository consumers;
    private final StaffRepository staff;
    private final LibraryRepository libraries;
    private final SeatRepository seats;
    private final BookingRepository bookings;
    private final ComplaintRepository complaints;
    private final ReviewService reviews;

    public AdminService(ConsumerRepository consumers, StaffRepository staff, LibraryRepository libraries,
                        SeatRepository seats, BookingRepository bookings, ComplaintRepository complaints,
                        ReviewService reviews) {
        this.consumers = consumers;
        this.staff = staff;
        this.libraries = libraries;
        this.seats = seats;
        this.bookings = bookings;
        this.complaints = complaints;
        this.reviews = reviews;
    }

    public AdminStats stats() {
        return new AdminStats(
                consumers.count(),
                staff.countByRole(Role.LIBRARIAN),
                staff.countByRole(Role.ADMIN),
                libraries.countByStatus(LibraryStatus.APPROVED),
                libraries.countByStatus(LibraryStatus.PENDING),
                libraries.countByStatus(LibraryStatus.REJECTED),
                bookings.count(),
                bookings.sumAmountExcluding(BookingStatus.CANCELLED),
                complaints.countByStatusNot("RESOLVED"));
    }

    /** Consumers from MongoDB + librarians/admins from SQLite, in one list. */
    public List<UserRow> users() {
        List<UserRow> rows = new ArrayList<>();
        for (Consumer c : consumers.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))) {
            rows.add(new UserRow(c.getId(), "CONSUMER", c.getName(), c.getEmail(), c.getCity(),
                    c.isActive(), c.getCreatedAt(), "MongoDB"));
        }
        for (StaffUser u : staff.findAllByOrderByCreatedAtDesc()) {
            rows.add(new UserRow(String.valueOf(u.getId()), u.getRole().name(), u.getName(), u.getEmail(),
                    u.getCity(), u.isActive(), u.getCreatedAt(), "SQLite"));
        }
        rows.sort(Comparator.comparingLong(UserRow::createdAt).reversed());
        return rows;
    }

    public void setActive(String role, String id, boolean active) {
        if ("CONSUMER".equals(role)) {
            Consumer c = consumers.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
            c.setActive(active);
            consumers.save(c);
            return;
        }
        StaffUser u = staff.findById(Long.valueOf(id)).orElseThrow(() -> ApiException.notFound("User not found"));
        if (u.getRole() == Role.ADMIN && !active) throw ApiException.badRequest("Admins can't be blocked here");
        u.setActive(active);
        staff.save(u);
    }

    public OwnerStats ownerStats(Long ownerId) {
        List<Library> mine = libraries.findByOwnerIdOrderByCreatedAtDesc(ownerId);
        List<Long> ids = mine.stream().map(Library::getId).toList();
        long approved = mine.stream().filter(l -> l.getStatus() == LibraryStatus.APPROVED).count();
        if (ids.isEmpty()) return new OwnerStats(0, 0, 0, 0, 0, 0, 0, null, 0);

        long totalSeats = seats.countByLibraryIdInAndActiveTrue(ids);
        List<Booking> today = bookings.findCovering(ids, LocalDate.now().toString())
                .stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).toList();
        long checkedIn = today.stream().filter(b -> b.getStatus() == BookingStatus.CHECKED_IN).count();
        // a pass's price is spread over its days, so "today's revenue" stays fair
        long revenue = today.stream().mapToLong(b -> b.getAmount() / b.getDays()).sum();
        int occupancy = totalSeats == 0 ? 0 : (int) Math.min(100, Math.round(today.size() * 100.0 / totalSeats));
        RatingStats r = reviews.stats(ids.get(0));                // an owner has one library
        return new OwnerStats(mine.size(), approved, totalSeats, today.size(), checkedIn, revenue, occupancy,
                r.avg(), r.count());
    }
}

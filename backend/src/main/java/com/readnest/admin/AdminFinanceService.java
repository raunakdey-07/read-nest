package com.readnest.admin;

import com.readnest.booking.Booking;
import com.readnest.booking.BookingRepository;
import com.readnest.booking.BookingStatus;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.consumer.Consumer;
import com.readnest.consumer.ConsumerRepository;
import com.readnest.library.Library;
import com.readnest.library.LibraryRepository;
import com.readnest.library.LibraryStatus;
import com.readnest.notification.NotificationService;
import com.readnest.review.ReviewDtos.RatingStats;
import com.readnest.review.ReviewService;
import com.readnest.settings.PlatformSettings;
import com.readnest.staff.StaffRepository;
import com.readnest.staff.StaffUser;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Admin: money (commission, transactions, refunds), risk alerts, library ranking, analytics and CSV reports. */
@Service
public class AdminFinanceService {

    public record Settings(int commissionPercent, int walletCashbackPercent) {}

    public record TxRow(Long bookingId, String code, String libraryName, String studentName, String date, int days,
                        int amount, int commission, String paymentMode, boolean paid, String status,
                        Integer refundAmount, Long refundedAt, long createdAt) {}

    public record Alert(String key, String severity, String type, String title, String detail, String link,
                        boolean actioned, String actionNote) {}

    public record RankRow(Long libraryId, String name, String city, Double rating, long reviews, long bookings30,
                          int checkInRate, int boost, int commissionPercent, double score) {}

    public record Point(String date, long bookings, long gross, long commission) {}

    public record Count(String label, long value) {}

    public record Analytics(List<Point> daily, long gross30, long commission30, long bookings30, long newStudents30,
                            List<Count> byCity, List<Count> bySlot, List<Count> byPayment, List<Count> byPlan) {}

    private final BookingRepository bookings;
    private final LibraryRepository libraries;
    private final ConsumerRepository consumers;
    private final StaffRepository staff;
    private final PlatformSettings settings;
    private final ReviewService reviews;
    private final AlertActionRepository actions;
    private final NotificationService notify;

    public AdminFinanceService(BookingRepository bookings, LibraryRepository libraries, ConsumerRepository consumers,
                               StaffRepository staff, PlatformSettings settings, ReviewService reviews,
                               AlertActionRepository actions, NotificationService notify) {
        this.bookings = bookings;
        this.libraries = libraries;
        this.consumers = consumers;
        this.staff = staff;
        this.settings = settings;
        this.reviews = reviews;
        this.actions = actions;
        this.notify = notify;
    }

    // ---------------- settings ----------------

    public Settings settings() {
        return new Settings(settings.commissionPercent(), settings.cashbackPercent());
    }

    public Settings saveSettings(Settings s) {
        if (s.commissionPercent() < 0 || s.commissionPercent() > 40) throw ApiException.badRequest("Commission must be 0-40%");
        if (s.walletCashbackPercent() < 0 || s.walletCashbackPercent() > 10) throw ApiException.badRequest("Cashback must be 0-10%");
        settings.setInt(PlatformSettings.COMMISSION, s.commissionPercent());
        settings.setInt(PlatformSettings.CASHBACK, s.walletCashbackPercent());
        return settings();
    }

    // ---------------- transactions & refunds ----------------

    public List<TxRow> transactions() {
        return rows(bookings.findTop300ByOrderByCreatedAtDesc());
    }

    public List<TxRow> refundsDue() {
        return rows(bookings.findByStatusAndRefundedAtIsNullAndRefundAmountGreaterThanOrderByCancelledAtDesc(BookingStatus.CANCELLED, 0));
    }

    public TxRow markRefunded(Long bookingId) {
        Booking b = bookings.findById(bookingId).orElseThrow(() -> ApiException.notFound("Booking not found"));
        if (b.getStatus() != BookingStatus.CANCELLED || b.getRefundAmount() == null || b.getRefundAmount() == 0) {
            throw ApiException.badRequest("This booking has no refund due");
        }
        if (b.getRefundedAt() != null) throw ApiException.badRequest("Already refunded");
        b.setRefundedAt(System.currentTimeMillis());
        b = bookings.save(b);
        notify.toConsumer(b.getConsumerId(), "Refund sent ₹" + b.getRefundAmount(),
                "Your refund for booking " + b.getCode() + " has been sent.", "/c/bookings/" + b.getId());
        return rows(List.of(b)).get(0);
    }

    private List<TxRow> rows(List<Booking> list) {
        Map<Long, Library> libs = libMap(list);
        return list.stream().map(b -> new TxRow(b.getId(), b.getCode(),
                Optional.ofNullable(libs.get(b.getLibraryId())).map(Library::getName).orElse("?"), b.getConsumerName(),
                b.getDate(), b.getDays(), b.getAmount(), b.getCommission(), b.getPaymentMode(), b.isPaid(), b.getStatus().name(),
                b.getRefundAmount(), b.getRefundedAt(), b.getCreatedAt())).toList();
    }

    // ---------------- risk / fraud alerts ----------------

    /** Rules run on the latest data every time - nothing to schedule. Handled alerts stay visible as "Actioned". */
    public List<Alert> alerts() {
        LocalDate today = LocalDate.now();
        long since = today.minusDays(30).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        List<Booking> recent = bookings.findByCreatedAtGreaterThanEqual(since);
        Map<Long, Library> libs = libMap(recent);
        List<Alert> out = new ArrayList<>();

        // 1. students who cancel a lot
        recent.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED)
                .collect(Collectors.groupingBy(Booking::getConsumerId)).forEach((cid, l) -> {
                    if (l.size() >= 3) out.add(alert("CANCELS:" + cid, l.size() >= 6 ? "HIGH" : "MEDIUM", "Student",
                            l.get(0).getConsumerName() + " cancelled " + l.size() + " bookings",
                            "In the last 30 days. Could be holding seats and releasing them late.", "/a/users"));
                });
        // 2. no-shows: confirmed bookings whose last day has passed without a check-in
        recent.stream().filter(b -> b.getStatus() == BookingStatus.CONFIRMED && b.getEndDate().compareTo(today.toString()) < 0)
                .collect(Collectors.groupingBy(Booking::getConsumerId)).forEach((cid, l) -> {
                    if (l.size() >= 2) out.add(alert("NOSHOW:" + cid, "MEDIUM", "Student",
                            l.get(0).getConsumerName() + " didn't show up " + l.size() + " times",
                            "Booked seats that other students could have used.", "/a/users"));
                });
        // 3. seat hoarding: 3+ active bookings by one student on the same day
        recent.stream().filter(b -> b.getStatus() == BookingStatus.CONFIRMED && b.getDays() == 1)
                .collect(Collectors.groupingBy(b -> b.getConsumerId() + "|" + b.getDate())).forEach((k, l) -> {
                    if (l.size() >= 3) out.add(alert("HOARD:" + k, "HIGH", "Student",
                            l.get(0).getConsumerName() + " holds " + l.size() + " seats on " + l.get(0).getDate(),
                            "One person rarely needs several seats at once.", "/a/users"));
                });
        // 4. libraries with visits that were never marked paid (possible commission dodging)
        recent.stream().filter(b -> !b.isPaid() && b.getStatus() == BookingStatus.COMPLETED)
                .collect(Collectors.groupingBy(Booking::getLibraryId)).forEach((lid, l) -> {
                    if (l.size() >= 3) out.add(alert("UNPAID:" + lid, "HIGH", "Library",
                            name(libs, lid) + ": " + l.size() + " completed visits never marked paid",
                            "Students checked in and out, but no payment was recorded.", "/a/approvals"));
                });
        // 5. libraries with high cancellation rates
        recent.stream().collect(Collectors.groupingBy(Booking::getLibraryId)).forEach((lid, l) -> {
            long c = l.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
            if (l.size() >= 5 && c * 100 / l.size() >= 40) out.add(alert("LIBCANCEL:" + lid, "MEDIUM", "Library",
                    name(libs, lid) + ": " + (c * 100 / l.size()) + "% of bookings cancelled",
                    "Students may be finding the place different from the listing.", "/a/approvals"));
        });
        // 6. badly rated libraries
        List<Library> approved = libraries.findByStatusOrderByCreatedAtDesc(LibraryStatus.APPROVED);
        Map<Long, RatingStats> ratings = reviews.stats(approved.stream().map(Library::getId).toList());
        for (Library l : approved) {
            RatingStats r = ratings.get(l.getId());
            if (r != null && r.count() >= 3 && r.avg() <= 2.5) out.add(alert("LOWRATING:" + l.getId(), "MEDIUM", "Library",
                    l.getName() + " is rated " + r.avg() + "★", r.count() + " reviews. Consider contacting the owner.", "/a/approvals"));
        }

        Map<String, AlertAction> done = actions.findAllById(out.stream().map(Alert::key).toList()).stream()
                .collect(Collectors.toMap(AlertAction::getKey, Function.identity()));
        return out.stream().map(a -> {
            AlertAction x = done.get(a.key());
            return x == null ? a : new Alert(a.key(), a.severity(), a.type(), a.title(), a.detail(), a.link(), true,
                    x.getAdminName() + ": " + x.getNote());
        }).sorted(Comparator.comparing(Alert::actioned).thenComparing(a -> a.severity().equals("HIGH") ? 0 : 1)).toList();
    }

    public void actionAlert(AuthUser admin, String key, String note) {
        AlertAction a = new AlertAction();
        a.setKey(key);
        a.setNote(note == null || note.isBlank() ? "Reviewed" : note.trim());
        a.setAdminName(admin.name());
        actions.save(a);
    }

    private static Alert alert(String key, String sev, String type, String title, String detail, String link) {
        return new Alert(key, sev, type, title, detail, link, false, null);
    }

    // ---------------- ranking ----------------

    /** Score out of ~100: rating 40%, bookings in 30 days 30%, check-in rate 20%, admin boost +10 per level. */
    public List<RankRow> ranking() {
        List<Library> approved = libraries.findByStatusOrderByCreatedAtDesc(LibraryStatus.APPROVED);
        long since = LocalDate.now().minusDays(30).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Map<Long, List<Booking>> byLib = bookings.findByCreatedAtGreaterThanEqual(since).stream()
                .collect(Collectors.groupingBy(Booking::getLibraryId));
        Map<Long, RatingStats> ratings = reviews.stats(approved.stream().map(Library::getId).toList());
        String today = LocalDate.now().toString();
        return approved.stream().map(l -> {
            List<Booking> bl = byLib.getOrDefault(l.getId(), List.of());
            long live = bl.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).count();
            List<Booking> past = bl.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED && b.getEndDate().compareTo(today) < 0).toList();
            long showed = past.stream().filter(b -> b.getStatus() == BookingStatus.COMPLETED || b.getStatus() == BookingStatus.CHECKED_IN).count();
            int checkIn = past.isEmpty() ? 100 : (int) (showed * 100 / past.size());
            RatingStats r = ratings.getOrDefault(l.getId(), RatingStats.NONE);
            double score = (r.avg() == null ? 3.5 : r.avg()) / 5 * 40 + Math.min(live, 50) / 50.0 * 30 + checkIn / 100.0 * 20 + l.getBoost() * 10;
            return new RankRow(l.getId(), l.getName(), l.getCity(), r.avg(), r.count(), live, checkIn, l.getBoost(),
                    settings.commissionFor(l), Math.round(score * 10) / 10.0);
        }).sorted(Comparator.comparingDouble(RankRow::score).reversed()).toList();
    }

    // ---------------- analytics ----------------

    public Analytics analytics() {
        LocalDate today = LocalDate.now();
        ZoneId zone = ZoneId.systemDefault();
        long since = today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Booking> recent = bookings.findByCreatedAtGreaterThanEqual(since).stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED).toList();
        Map<String, List<Booking>> byDay = recent.stream().collect(Collectors.groupingBy(
                b -> Instant.ofEpochMilli(b.getCreatedAt()).atZone(zone).toLocalDate().toString()));
        List<Point> daily = new ArrayList<>();
        for (int i = 29; i >= 0; i--) {
            String d = today.minusDays(i).toString();
            List<Booking> l = byDay.getOrDefault(d, List.of());
            daily.add(new Point(d, l.size(), l.stream().mapToLong(Booking::getAmount).sum(), l.stream().mapToLong(Booking::getCommission).sum()));
        }
        Map<Long, Library> libs = libMap(recent);
        long newStudents = consumers.findAll().stream().filter(c -> c.getCreatedAt() >= since).count();
        return new Analytics(daily,
                recent.stream().mapToLong(Booking::getAmount).sum(),
                recent.stream().mapToLong(Booking::getCommission).sum(),
                recent.size(), newStudents,
                counts(recent, b -> Optional.ofNullable(libs.get(b.getLibraryId())).map(Library::getCity).orElse("?")),
                counts(recent, b -> b.getSlot().getLabel()),
                counts(recent, b -> switch (String.valueOf(b.getPaymentMode())) {
                    case "WALLET" -> "Wallet";
                    case "UPI_QR" -> "UPI QR";
                    default -> "At the desk";
                }),
                counts(recent, b -> b.getDays() == 30 ? "Month pass" : b.getDays() == 7 ? "Week pass" : "Single day"));
    }

    private static List<Count> counts(List<Booking> list, Function<Booking, String> key) {
        return list.stream().collect(Collectors.groupingBy(key, Collectors.counting())).entrySet().stream()
                .map(e -> new Count(e.getKey(), e.getValue())).sorted(Comparator.comparingLong(Count::value).reversed()).toList();
    }

    // ---------------- CSV reports ----------------

    public String csv(String type) {
        StringBuilder sb = new StringBuilder();
        switch (type) {
            case "bookings", "transactions" -> {
                sb.append("code,library,student,date,days,slot,status,amount,commission,payment,paid,refund,refunded\n");
                List<Booking> list = bookings.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
                Map<Long, Library> libs = libMap(list);
                for (Booking b : list) {
                    if (type.equals("transactions") && !b.isPaid() && b.getRefundAmount() == null) continue;
                    row(sb, b.getCode(), name(libs, b.getLibraryId()), b.getConsumerName(), b.getDate(), b.getDays(),
                            b.getSlot().getLabel(), b.getStatus(), b.getAmount(), b.getCommission(), b.getPaymentMode(),
                            b.isPaid() ? "yes" : "no", b.getRefundAmount() == null ? "" : b.getRefundAmount(),
                            b.getRefundedAt() == null ? "" : "yes");
                }
            }
            case "libraries" -> {
                sb.append("id,name,city,status,price_per_hour,owner,commission_percent,boost\n");
                List<Library> all = libraries.findAll();
                Map<Long, String> owners = staff.findAllById(all.stream().map(Library::getOwnerId).collect(Collectors.toSet()))
                        .stream().collect(Collectors.toMap(StaffUser::getId, StaffUser::getName));
                for (Library l : all) {
                    row(sb, l.getId(), l.getName(), l.getCity(), l.getStatus(), l.getPricePerHour(), owners.get(l.getOwnerId()),
                            settings.commissionFor(l), l.getBoost());
                }
            }
            case "users" -> {
                sb.append("role,name,email,city,active,database\n");
                for (Consumer c : consumers.findAll()) row(sb, "STUDENT", c.getName(), c.getEmail(), c.getCity(), c.isActive(), "MongoDB");
                for (StaffUser u : staff.findAllByOrderByCreatedAtDesc()) row(sb, u.getRole(), u.getName(), u.getEmail(), u.getCity(), u.isActive(), "SQLite");
            }
            default -> throw ApiException.notFound("Unknown report " + type);
        }
        return sb.toString();
    }

    private static void row(StringBuilder sb, Object... cells) {
        for (int i = 0; i < cells.length; i++) {
            String v = cells[i] == null ? "" : String.valueOf(cells[i]);
            if (v.startsWith("=") || v.startsWith("+") || v.startsWith("-") || v.startsWith("@")) v = "'" + v;  // no spreadsheet formulas
            if (v.contains(",") || v.contains("\"") || v.contains("\n")) v = "\"" + v.replace("\"", "\"\"") + "\"";
            sb.append(i == 0 ? "" : ",").append(v);
        }
        sb.append('\n');
    }

    private Map<Long, Library> libMap(List<Booking> list) {
        return libraries.findAllById(list.stream().map(Booking::getLibraryId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Library::getId, Function.identity()));
    }

    private static String name(Map<Long, Library> libs, Long id) {
        Library l = libs.get(id);
        return l == null ? "Library #" + id : l.getName();
    }
}

package com.readnest.booking;

import com.readnest.booking.BookingDtos.*;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.common.GeoUtils;
import com.readnest.kyc.OwnerKyc;
import com.readnest.kyc.OwnerKycRepository;
import com.readnest.library.*;
import com.readnest.library.LibraryDtos.SeatView;
import com.readnest.library.LibraryDtos.ZoneLive;
import com.readnest.settings.PlatformSettings;
import com.readnest.wallet.WalletService;
import java.time.DayOfWeek;
import com.readnest.notification.NotificationService;
import com.readnest.offer.OfferService;
import com.readnest.review.ReviewService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Seat availability, day / week / month bookings, coupons, cancellation with refund rules,
 * check-in (by the owner or by GPS), check-out, payments and the owner's live seat status.
 */
@Service
public class BookingService {

    /** Statuses that keep a seat occupied. */
    private static final List<BookingStatus> ACTIVE = List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN);
    private static final Set<Integer> PLANS = Set.of(1, 7, 30);
    private static final double SELF_CHECK_IN_KM = 0.3;          // student must be within 300 m
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingRepository bookings;
    private final LibraryRepository libraries;
    private final SeatRepository seats;
    private final LibraryService libraryService;
    private final OwnerKycRepository kycRepo;
    private final OfferService offers;
    private final ReviewService reviews;
    private final NotificationService notify;
    private final WalletService wallet;
    private final PlatformSettings settings;
    private final SeatHoldRepository holds;
    private final com.readnest.payment.RazorpayClient razorpay;

    public BookingService(BookingRepository bookings, LibraryRepository libraries, SeatRepository seats,
                          LibraryService libraryService, OwnerKycRepository kycRepo, OfferService offers,
                          ReviewService reviews, NotificationService notify, WalletService wallet,
                          PlatformSettings settings, SeatHoldRepository holds,
                          com.readnest.payment.RazorpayClient razorpay) {
        this.bookings = bookings;
        this.libraries = libraries;
        this.seats = seats;
        this.libraryService = libraryService;
        this.kycRepo = kycRepo;
        this.offers = offers;
        this.reviews = reviews;
        this.notify = notify;
        this.wallet = wallet;
        this.settings = settings;
        this.holds = holds;
        this.razorpay = razorpay;
    }

    // ---------------- availability ----------------

    /** Seats free for this slot on EVERY day from date to date + days - 1. */
    public List<SeatView> availability(Long libraryId, String date, Slot slot, int days) {
        Library l = approvedLibrary(libraryId);
        LocalDate from = parseDate(date);
        int d = plan(days);
        String to = from.plusDays(d - 1L).toString();
        requireOpen(l, date, to);
        Set<Long> taken = activeBookings(l.getId(), date, to, slot).keySet();
        return seats.findByLibraryIdOrderByIdAsc(l.getId()).stream()
                .map(s -> new SeatView(s.getId(), s.getLabel(), s.getType().name(), s.getPriceMultiplier(),
                        s.isActive(), !s.isActive() || taken.contains(s.getId()), s.getZone()))
                .toList();
    }

    /** Free seats per zone for one day + slot - the "Live availability" card on the library page. */
    public List<ZoneLive> liveByZone(Long libraryId, String date, Slot slot) {
        Library l = approvedLibrary(libraryId);
        parseDate(date);
        boolean closed = libraryService.closedBetween(l.getId(), date, date).isPresent();
        Set<Long> taken = activeBookings(l.getId(), date, date, slot).keySet();
        Map<String, long[]> zones = new LinkedHashMap<>();
        for (Seat s : seats.findByLibraryIdOrderByIdAsc(l.getId())) {
            if (!s.isActive()) continue;
            long[] c = zones.computeIfAbsent(s.getZone(), k -> new long[2]);
            c[0]++;
            if (!closed && !taken.contains(s.getId())) c[1]++;
        }
        return zones.entrySet().stream().map(e -> new ZoneLive(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();
    }

    public boolean seatHasBookings(Long seatId) {
        return bookings.existsBySeatId(seatId);
    }

    private void requireOpen(Library l, String from, String to) {
        libraryService.closedBetween(l.getId(), from, to).ifPresent(c -> {
            throw ApiException.badRequest(l.getName() + " is closed on " + c.getDate() + " (" + c.getReason() + "). Pick other dates.");
        });
    }

    /** seatId -> the booking holding it somewhere in [from, to] for an overlapping slot. */
    private Map<Long, Booking> activeBookings(Long libraryId, String from, String to, Slot slot) {
        Map<Long, Booking> map = new HashMap<>();
        for (Booking b : bookings.findOverlapping(libraryId, ACTIVE, from, to)) {
            if (!b.getSlot().overlaps(slot)) continue;
            Booking existing = map.get(b.getSeatId());
            // if two bookings overlap the window (e.g. Morning + Evening vs Full day), show the checked-in one
            if (existing == null || b.getStatus() == BookingStatus.CHECKED_IN) map.put(b.getSeatId(), b);
        }
        return map;
    }

    /** Owner's live layout: every seat with FREE / BOOKED / CHECKED_IN / OFF and who is sitting there. */
    public List<SeatStatusView> occupancy(Long ownerId, Long libraryId, String date, Slot slot) {
        Library l = libraryService.owned(ownerId, libraryId);
        parseDate(date);
        Map<Long, Booking> held = activeBookings(l.getId(), date, date, slot);
        return seats.findByLibraryIdOrderByIdAsc(l.getId()).stream().map(s -> {
            Booking b = held.get(s.getId());
            String status = !s.isActive() ? "OFF" : b == null ? "FREE"
                    : b.getStatus() == BookingStatus.CHECKED_IN ? "CHECKED_IN" : "BOOKED";
            return new SeatStatusView(s.getId(), s.getLabel(), s.getType().name(), s.getPriceMultiplier(), s.isActive(),
                    status, b == null ? null : b.getConsumerName(), b == null ? null : b.getCode(),
                    b == null ? null : b.getSlot().getLabel() + (b.getDays() > 1 ? " · " + b.getDays() + "-day pass" : ""),
                    s.getZone());
        }).toList();
    }

    // ---------------- price ----------------

    /** Price breakdown for a booking request, without saving anything. */
    public Quote quote(CreateBookingRequest r) {
        Library l = approvedLibrary(r.libraryId());
        Seat seat = seatOf(l, r.seatId());
        return quote(l, seat, r).quote();
    }

    private record Priced(Quote quote, OfferService.Applied coupon) {}

    private Priced quote(Library l, Seat seat, CreateBookingRequest r) {
        int days = plan(r.days());
        LocalDate start = parseDate(r.date());
        int perDay = price(l, seat, r.slot(), start);
        int gross = 0;
        for (int i = 0; i < days; i++) gross += price(l, seat, r.slot(), start.plusDays(i));   // weekends may cost more
        int planPercent = days == 30 ? l.getMonthDiscount() : days == 7 ? l.getWeekDiscount() : 0;
        int planDiscount = (int) Math.round(gross * planPercent / 100.0);
        OfferService.Applied c = offers.apply(l.getId(), r.couponCode(), gross - planDiscount);
        int total = Math.max(0, gross - planDiscount - c.discount());
        String end = parseDate(r.date()).plusDays(days - 1L).toString();
        String code = c.coupon() == null ? null : c.coupon().getCode();
        return new Priced(new Quote(perDay, days, gross, planPercent, planDiscount, code, c.discount(), c.error(),
                total, end), c);
    }

    // ---------------- consumer actions ----------------

    /**
     * Three layers stop double booking:
     *  1. the Java check below (friendly message),
     *  2. synchronized (one booking at a time in this server),
     *  3. the seat_holds UNIQUE constraint in the database (works even with many servers).
     * @Transactional = the booking and its holds are saved together, or not at all.
     */
    @Transactional
    public synchronized BookingView create(AuthUser me, CreateBookingRequest r) {
        Library l = approvedLibrary(r.libraryId());
        Seat seat = seatOf(l, r.seatId());
        if (!seat.isActive()) throw ApiException.badRequest("This seat is not available");

        LocalDate date = parseDate(r.date());
        LocalDate today = LocalDate.now();
        if (date.isBefore(today)) throw ApiException.badRequest("You can't book a past date");
        if (date.isAfter(today.plusDays(30))) throw ApiException.badRequest("You can start a booking up to 30 days ahead");
        if (date.equals(today) && LocalTime.now().getHour() >= r.slot().getEndHour()) {
            throw ApiException.badRequest("This time slot is already over for today");
        }
        Priced p = quote(l, seat, r);
        if (p.coupon().error() != null) throw ApiException.badRequest(p.coupon().error());
        requireOpen(l, r.date(), p.quote().endDate());
        if (activeBookings(l.getId(), r.date(), p.quote().endDate(), r.slot()).containsKey(seat.getId())) {
            throw ApiException.conflict(p.quote().days() > 1
                    ? "This seat is taken on some of those days. Pick another seat."
                    : "Sorry, this seat was just booked. Please pick another one.");
        }

        String mode = r.paymentMode() == null ? "PAY_AT_LIBRARY" : r.paymentMode();
        if (!List.of("PAY_AT_LIBRARY", "UPI_QR", "WALLET", "ONLINE").contains(mode)) mode = "PAY_AT_LIBRARY";
        if (mode.equals("ONLINE") && !razorpay.enabled()) throw ApiException.badRequest("Online payment is not set up yet. Choose another payment method.");
        if (mode.equals("UPI_QR") && upiOf(l) == null) throw ApiException.badRequest("This library doesn't accept UPI yet");
        if (mode.equals("WALLET") && wallet.balance(me.id()) < p.quote().total()) {
            throw ApiException.badRequest("Not enough money in your wallet. Add money or choose another payment method.");
        }

        Booking b = new Booking();
        b.setCode(newCode());
        b.setConsumerId(me.id());
        b.setConsumerName(me.name());
        b.setLibraryId(l.getId());
        b.setSeatId(seat.getId());
        b.setSeatLabel(seat.getLabel());
        b.setDate(r.date());
        b.setEndDate(p.quote().endDate());
        b.setDays(p.quote().days());
        b.setSlot(r.slot());
        b.setBaseAmount(p.quote().gross());
        b.setDiscount(p.quote().planDiscount() + p.quote().couponDiscount());
        b.setCouponCode(p.quote().couponCode());
        b.setAmount(p.quote().total());
        b.setPaymentMode(mode);
        b.setPaid(false);
        b.setCommission((int) Math.round(p.quote().total() * settings.commissionFor(l) / 100.0));
        b.setStatus(BookingStatus.CONFIRMED);
        b = bookings.save(b);
        holdSeat(b);                      // the database refuses this if the seat is already held

        if (mode.equals("WALLET")) {
            // the wallet is charged LAST: if it can't pay, throwing rolls back the booking and its holds
            if (!wallet.tryDebit(me.id(), b.getAmount(), "Seat " + b.getSeatLabel() + " at " + l.getName(), b.getCode())) {
                throw ApiException.badRequest("Not enough money in your wallet.");
            }
            b.setPaid(true);
            b.setPaidAt(System.currentTimeMillis());
            b = bookings.save(b);
            int cashback = b.getAmount() * settings.cashbackPercent() / 100;
            if (cashback > 0) wallet.credit(me.id(), cashback, "CASHBACK", settings.cashbackPercent() + "% cashback", b.getCode());
        }
        if (p.coupon().coupon() != null) offers.markUsed(p.coupon().coupon());

        String what = "Seat " + b.getSeatLabel() + " · " + b.getSlot().getLabel() + " · " + describeDates(b);
        notify.toConsumer(me.id(), "Booking confirmed ✅", l.getName() + " — " + what, "/c/bookings/" + b.getId());
        notify.toLibrarian(l.getOwnerId(), "New booking " + b.getCode(), me.name() + " — " + what, "/o/bookings");
        return toView(b, l, false);
    }

    /** Insert one seat_holds row per day + part. A UNIQUE violation means someone else got the seat first. */
    void holdSeat(Booking b) {
        List<SeatHold> rows = BookingRules.holds(LocalDate.parse(b.getDate()), b.getDays(), b.getSlot()).stream()
                .map(h -> new SeatHold(b.getSeatId(), h[0], h[1], b.getId())).toList();
        try {
            holds.saveAllAndFlush(rows);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Sorry, this seat was just booked by someone else. Please pick another one.");
        }
    }

    /** Frees the seat again (cancel, expired online payment). */
    void releaseSeat(Booking b) {
        holds.releaseBooking(b.getId());
    }

    public List<BookingView> mine(AuthUser me) {
        List<Booking> list = bookings.findByConsumerIdOrderByCreatedAtDesc(me.id());
        Set<Long> reviewed = reviews.reviewedBookingIds(list.stream().map(Booking::getId).toList());
        return withLibraries(list, reviewed);
    }

    /**
     * Refund rules (only if the student already paid):
     *  - not started yet: 6h+ before start = 100%, 2-6h = 50%, less = 0%
     *  - a week / month pass that already started: the unused days after today are refunded
     */
    @Transactional
    public CancelResult cancel(AuthUser me, Long bookingId) {
        Booking b = bookings.findById(bookingId)
                .filter(x -> x.getConsumerId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Booking not found"));
        if (b.getStatus() != BookingStatus.CONFIRMED) throw ApiException.badRequest("Only upcoming bookings can be cancelled");

        int percent = BookingRules.refundPercent(LocalDate.parse(b.getDate()), b.getSlot().getStartHour(), b.getDays(),
                LocalDate.parse(b.getEndDate()), LocalDateTime.now());
        int refund = b.isPaid() ? b.getAmount() * percent / 100 : 0;   // nothing to refund if never paid
        int cashbackBack = 0;
        if (refund > 0 && "WALLET".equals(b.getPaymentMode())) {
            // the wallet cashback was a reward for paying; when money comes back, the cashback goes back too
            // (otherwise booking + cancelling again and again would earn free money)
            cashbackBack = Math.min(refund, wallet.cashbackFor(me.id(), b.getCode()));
            refund -= cashbackBack;
        }

        b.setStatus(BookingStatus.CANCELLED);
        b.setCancelledAt(System.currentTimeMillis());
        b.setRefundAmount(refund);
        if (refund > 0 && "WALLET".equals(b.getPaymentMode())) {
            wallet.credit(me.id(), refund, "REFUND", "Refund for cancelled seat " + b.getSeatLabel()
                    + (cashbackBack > 0 ? " (₹" + cashbackBack + " cashback returned)" : ""), b.getCode());
            b.setRefundedAt(System.currentTimeMillis());          // wallet refunds are instant
        }
        b.setCommission(0);                                       // no commission on a cancelled booking
        b = bookings.save(b);
        releaseSeat(b);
        Library l = libraries.findById(b.getLibraryId()).orElse(null);
        if (l != null) {
            notify.toLibrarian(l.getOwnerId(), "Booking cancelled " + b.getCode(),
                    b.getConsumerName() + " cancelled seat " + b.getSeatLabel() + " (" + describeDates(b) + ")"
                            + (refund > 0 && b.getRefundedAt() == null ? ". Refund ₹" + refund + " due." : "."), "/o/bookings");
        }
        return new CancelResult(toView(b, l, false), percent, refund);
    }

    /** Student checks in from their phone: must be at the library (GPS within 300 m) during the slot. */
    public BookingView selfCheckIn(AuthUser me, Long bookingId, double lat, double lng, String deskCode) {
        Booking b = bookings.findById(bookingId)
                .filter(x -> x.getConsumerId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Booking not found"));
        Library l = libraries.findById(b.getLibraryId()).orElseThrow(() -> ApiException.notFound("Library not found"));
        requireCheckInWindow(b);
        int hour = LocalTime.now().getHour();
        if (hour < b.getSlot().getStartHour() - 1 || hour >= b.getSlot().getEndHour()) {
            throw ApiException.badRequest("Self check-in opens 1 hour before your slot (" + b.getSlot().getLabel() + ")");
        }
        // 1) the desk QR: proves the student is physically at the desk, even if GPS is faked
        if (b.getCheckInAttempts() >= 5) throw ApiException.badRequest("Too many wrong codes. Please check in at the desk.");
        if (l.getCheckinCode() == null || !CheckinCodes.matches(deskCode, l.getId(), l.getCheckinCode())) {
            b.setCheckInAttempts(b.getCheckInAttempts() + 1);
            bookings.save(b);
            throw ApiException.badRequest(l.getCheckinCode() == null
                    ? "This library hasn't put up its check-in QR yet. Please check in at the desk."
                    : "That isn't this library's check-in code. Scan the QR at the desk (" + (5 - b.getCheckInAttempts()) + " tries left).");
        }
        // 2) GPS: must also be within 300 m
        double km = GeoUtils.distanceKm(lat, lng, l.getLat(), l.getLng());
        if (km > SELF_CHECK_IN_KM) {
            throw ApiException.badRequest("You seem to be " + GeoUtils.round1(km) + " km away. Go to the library or show your QR at the desk.");
        }
        b.setStatus(BookingStatus.CHECKED_IN);
        b.setCheckedInAt(System.currentTimeMillis());
        b = bookings.save(b);
        notify.toLibrarian(l.getOwnerId(), "Self check-in · seat " + b.getSeatLabel(),
                b.getConsumerName() + " checked in with GPS (" + b.getCode() + ")", "/o/bookings");
        return toView(b, l, false);
    }

    // ---------------- librarian actions ----------------

    /** date given = every booking that covers that day (passes included); no date = latest 50. */
    public List<BookingView> forOwner(Long ownerId, String date) {
        List<Long> libIds = libraries.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(Library::getId).toList();
        if (libIds.isEmpty()) return List.of();
        List<Booking> list = (date == null || date.isBlank())
                ? bookings.findTop50ByLibraryIdInOrderByCreatedAtDesc(libIds)
                : bookings.findCovering(libIds, date);
        return withLibraries(list, Set.of());
    }

    public BookingView checkIn(Long ownerId, String code) {
        Booking b = ownedBooking(ownerId, code);
        requireCheckInWindow(b);
        b.setStatus(BookingStatus.CHECKED_IN);
        b.setCheckedInAt(System.currentTimeMillis());
        b = bookings.save(b);
        Library l = libraries.findById(b.getLibraryId()).orElse(null);
        notify.toConsumer(b.getConsumerId(), "Checked in ✔", "Seat " + b.getSeatLabel()
                + (l == null ? "" : " at " + l.getName()) + ". Happy studying!", "/c/bookings/" + b.getId());
        return toView(b, l, false);
    }

    /** A pass with days left goes back to CONFIRMED (student comes again tomorrow); otherwise COMPLETED. */
    public BookingView checkOut(Long ownerId, String code) {
        Booking b = ownedBooking(ownerId, code);
        if (b.getStatus() != BookingStatus.CHECKED_IN) throw ApiException.badRequest("Student is not checked in");
        boolean daysLeft = LocalDate.now().isBefore(LocalDate.parse(b.getEndDate()));
        b.setStatus(daysLeft ? BookingStatus.CONFIRMED : BookingStatus.COMPLETED);
        return toView(bookings.save(b), libraries.findById(b.getLibraryId()).orElse(null), false);
    }

    /** Owner confirms the money arrived (cash at desk or UPI to their QR). */
    public BookingView markPaid(Long ownerId, String code) {
        Booking b = ownedBooking(ownerId, code);
        if (b.getStatus() == BookingStatus.CANCELLED) throw ApiException.badRequest("This booking was cancelled");
        b.setPaid(true);
        b.setPaidAt(System.currentTimeMillis());
        b = bookings.save(b);
        Library l = libraries.findById(b.getLibraryId()).orElse(null);
        notify.toConsumer(b.getConsumerId(), "Payment received ₹" + b.getAmount(),
                (l == null ? "The library" : l.getName()) + " confirmed your payment for " + b.getCode(), "/c/bookings/" + b.getId());
        return toView(b, l, false);
    }

    // ---------------- helpers ----------------

    /**
     * Price for ONE day = hourly rate x hours x seat multiplier.
     * Full-day slot gets 20% off. The owner's peak slot and weekends can cost a little more.
     */
    public static int price(Library l, Seat s, Slot slot, LocalDate day) {
        return BookingRules.dayPrice(l.getPricePerHour(), slot, s.getPriceMultiplier(), l.getPeakSlot(), l.getPeakPercent(),
                l.getWeekendPercent(), day);
    }

    private static int plan(Integer days) {
        if (days == null) return 1;
        if (!PLANS.contains(days)) throw ApiException.badRequest("Choose 1 day, a 7-day pass or a 30-day pass");
        return days;
    }

    private static String describeDates(Booking b) {
        return b.getDays() == 1 ? b.getDate() : b.getDays() + " days from " + b.getDate();
    }

    /** CONFIRMED and today is one of the booked days. */
    private void requireCheckInWindow(Booking b) {
        if (b.getStatus() != BookingStatus.CONFIRMED) throw ApiException.badRequest("Booking is " + b.getStatus());
        String today = LocalDate.now().toString();
        if (today.compareTo(b.getDate()) < 0 || today.compareTo(b.getEndDate()) > 0) {
            throw ApiException.badRequest(b.getDays() == 1
                    ? "This booking is for " + b.getDate() + ", not today"
                    : "This pass is valid " + b.getDate() + " to " + b.getEndDate());
        }
    }

    private Seat seatOf(Library l, Long seatId) {
        return seats.findById(seatId)
                .filter(s -> s.getLibraryId().equals(l.getId()))
                .orElseThrow(() -> ApiException.notFound("Seat not found in this library"));
    }

    private String upiOf(Library l) {
        if (l == null) return null;
        return kycRepo.findByOwnerId(l.getOwnerId())
                .filter(k -> k.getUpiQrFile() != null)
                .map(OwnerKyc::getUpiId).orElse(null);
    }

    private Booking ownedBooking(Long ownerId, String code) {
        Booking b = bookings.findByCode(code.trim().toUpperCase())
                .orElseThrow(() -> ApiException.notFound("No booking with code " + code));
        libraryService.owned(ownerId, b.getLibraryId());   // throws 403 if it's another owner's library
        return b;
    }

    private Library approvedLibrary(Long id) {
        Library l = libraries.findById(id).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (l.getStatus() != LibraryStatus.APPROVED) throw ApiException.badRequest("This library is not accepting bookings");
        return l;
    }

    private LocalDate parseDate(String date) {
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException | NullPointerException e) {
            throw ApiException.badRequest("Date must look like 2026-11-03");
        }
    }

    private String newCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder("RN");
            for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            code = sb.toString();
        } while (bookings.existsByCode(code));
        return code;
    }

    private List<BookingView> withLibraries(List<Booking> list, Set<Long> reviewed) {
        Map<Long, Library> libs = libraries.findAllById(list.stream().map(Booking::getLibraryId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Library::getId, Function.identity()));
        return list.stream().map(b -> toView(b, libs.get(b.getLibraryId()), reviewed.contains(b.getId()))).toList();
    }

    private BookingView toView(Booking b, Library l, boolean reviewed) {
        return new BookingView(b.getId(), b.getCode(), b.getLibraryId(),
                l == null ? "Library" : l.getName(), l == null ? "" : l.getAddress() + ", " + l.getCity(),
                l == null ? 0 : l.getLat(), l == null ? 0 : l.getLng(),
                b.getSeatId(), b.getSeatLabel(), b.getDate(), b.getSlot().name(), b.getSlot().getLabel(),
                b.getSlot().getStartHour(), b.getSlot().getEndHour(), b.getAmount(), b.getStatus().name(),
                b.getPaymentMode(), b.getCreatedAt(), b.getCheckedInAt(), b.getRefundAmount(), b.getConsumerName(),
                b.isPaid(), upiOf(l),
                b.getDays(), b.getEndDate(), b.getBaseAmount(), b.getDiscount(), b.getCouponCode(), reviewed,
                l == null ? null : l.getPhone());
    }
}

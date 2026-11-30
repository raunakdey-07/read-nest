package com.readnest.finance;

import com.readnest.booking.Booking;
import com.readnest.booking.BookingRepository;
import com.readnest.booking.BookingStatus;
import com.readnest.common.ApiException;
import com.readnest.library.*;
import com.readnest.review.ReviewDtos.RatingStats;
import com.readnest.review.ReviewService;
import com.readnest.settings.PlatformSettings;
import org.springframework.stereotype.Service;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Owner money + insights.
 * Money model: cash / UPI is paid straight to the owner; wallet payments are collected by ReadNest.
 * Every week ReadNest pays the owner: wallet money collected - commission on ALL paid bookings.
 */
@Service
public class OwnerFinanceService {

    public record BankView(String holderName, String bankName, String ifsc, String accountMasked, boolean saved) {}

    public record BankRequest(String holderName, String bankName, String ifsc, String accountNumber) {}

    public record Week(String weekStart, String weekEnd, int bookings, int collectedByYou, int collectedByReadNest,
                       int commission, int payout, String status) {}

    public record Earnings(int commissionPercent, int grossPaid, int collectedByYou, int collectedByReadNest,
                           int commission, int netEarnings, int unpaidAmount, int refundsDue, int nextPayout,
                           String nextPayoutDate, List<Week> weeks, BankView bank) {}

    public record DayPoint(String date, int bookings, int revenue) {}

    public record Count(String label, long value) {}

    public record ZoneOccupancy(String zone, long seats, long bookedToday, int percent) {}

    public record Insights(List<DayPoint> daily, List<Count> bySlot, List<Count> byPlan, List<ZoneOccupancy> zones,
                           int checkInRate, int cancelRate, long uniqueStudents, long repeatStudents,
                           Double rating, long reviewCount, List<String> tips) {}

    private final BookingRepository bookings;
    private final LibraryRepository libraries;
    private final SeatRepository seats;
    private final OwnerBankRepository banks;
    private final PlatformSettings settings;
    private final ReviewService reviews;

    public OwnerFinanceService(BookingRepository bookings, LibraryRepository libraries, SeatRepository seats,
                               OwnerBankRepository banks, PlatformSettings settings, ReviewService reviews) {
        this.bookings = bookings;
        this.libraries = libraries;
        this.seats = seats;
        this.banks = banks;
        this.settings = settings;
        this.reviews = reviews;
    }

    // ---------------- bank ----------------

    public BankView bank(Long ownerId) {
        return banks.findById(ownerId)
                .map(b -> new BankView(b.getHolderName(), b.getBankName(), b.getIfsc(), "XXXX XXXX " + b.getAccountLast4(), true))
                .orElse(new BankView(null, null, null, null, false));
    }

    public BankView saveBank(Long ownerId, BankRequest r) {
        String acc = r.accountNumber() == null ? "" : r.accountNumber().replaceAll("\\s", "");
        String ifsc = r.ifsc() == null ? "" : r.ifsc().trim().toUpperCase();
        if (r.holderName() == null || r.holderName().isBlank()) throw ApiException.badRequest("Enter the account holder's name");
        if (!acc.matches("\\d{9,18}")) throw ApiException.badRequest("Account number must be 9 to 18 digits");
        if (!ifsc.matches("[A-Z]{4}0[A-Z0-9]{6}")) throw ApiException.badRequest("IFSC must look like SBIN0001234");
        OwnerBank b = banks.findById(ownerId).orElseGet(OwnerBank::new);
        b.setOwnerId(ownerId);
        b.setHolderName(r.holderName().trim());
        b.setBankName(r.bankName() == null ? "" : r.bankName().trim());
        b.setIfsc(ifsc);
        b.setAccountLast4(acc.substring(acc.length() - 4));
        b.setUpdatedAt(System.currentTimeMillis());
        banks.save(b);
        return bank(ownerId);
    }

    // ---------------- earnings ----------------

    public Earnings earnings(Long ownerId) {
        Library lib = myLibrary(ownerId);
        List<Booking> all = bookings.findByLibraryIdInAndCreatedAtGreaterThanEqual(List.of(lib.getId()), 0);
        List<Booking> paid = all.stream().filter(b -> b.isPaid() && b.getStatus() != BookingStatus.CANCELLED).toList();
        int byYou = sum(paid.stream().filter(b -> !"WALLET".equals(b.getPaymentMode())).toList());
        int byUs = sum(paid.stream().filter(b -> "WALLET".equals(b.getPaymentMode())).toList());
        int commission = paid.stream().mapToInt(Booking::getCommission).sum();
        int unpaid = all.stream().filter(b -> !b.isPaid() && (b.getStatus() == BookingStatus.CONFIRMED
                || b.getStatus() == BookingStatus.CHECKED_IN || b.getStatus() == BookingStatus.COMPLETED)).mapToInt(Booking::getAmount).sum();
        int refundsDue = all.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED && b.getRefundedAt() == null
                && b.getRefundAmount() != null).mapToInt(Booking::getRefundAmount).sum();

        // weekly settlements: last 8 weeks, Monday-Sunday, grouped by when the money was received
        ZoneId zone = ZoneId.systemDefault();
        LocalDate thisMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<Week> weeks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            LocalDate start = thisMonday.minusWeeks(i);
            LocalDate end = start.plusDays(6);
            List<Booking> inWeek = paid.stream().filter(b -> {
                LocalDate d = Instant.ofEpochMilli(b.getPaidAt() == null ? b.getCreatedAt() : b.getPaidAt()).atZone(zone).toLocalDate();
                return !d.isBefore(start) && !d.isAfter(end);
            }).toList();
            int you = sum(inWeek.stream().filter(b -> !"WALLET".equals(b.getPaymentMode())).toList());
            int us = sum(inWeek.stream().filter(b -> "WALLET".equals(b.getPaymentMode())).toList());
            int com = inWeek.stream().mapToInt(Booking::getCommission).sum();
            weeks.add(new Week(start.toString(), end.toString(), inWeek.size(), you, us, com, us - com,
                    i == 0 ? "THIS_WEEK" : "SETTLED"));
        }
        Week current = weeks.get(0);
        return new Earnings(settings.commissionFor(lib), byYou + byUs, byYou, byUs, commission, byYou + byUs - commission,
                unpaid, refundsDue, current.payout(), thisMonday.plusWeeks(1).toString(), weeks, bank(ownerId));
    }

    // ---------------- insights ----------------

    public Insights insights(Long ownerId) {
        Library lib = myLibrary(ownerId);
        LocalDate today = LocalDate.now();
        long since = today.minusDays(29).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        List<Booking> recent = bookings.findByLibraryIdInAndCreatedAtGreaterThanEqual(List.of(lib.getId()), since);
        ZoneId zone = ZoneId.systemDefault();

        Map<String, List<Booking>> byDay = recent.stream().collect(Collectors.groupingBy(
                b -> Instant.ofEpochMilli(b.getCreatedAt()).atZone(zone).toLocalDate().toString()));
        List<DayPoint> daily = new ArrayList<>();
        for (int i = 13; i >= 0; i--) {
            String d = today.minusDays(i).toString();
            List<Booking> l = byDay.getOrDefault(d, List.of()).stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).toList();
            daily.add(new DayPoint(d, l.size(), sum(l)));
        }
        List<Booking> live = recent.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).toList();
        Map<String, Long> slots = live.stream().collect(Collectors.groupingBy(b -> b.getSlot().getLabel(), LinkedHashMap::new, Collectors.counting()));
        List<Count> bySlot = slots.entrySet().stream().map(e -> new Count(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(Count::value).reversed()).toList();
        List<Count> byPlan = List.of(
                new Count("Single day", live.stream().filter(b -> b.getDays() == 1).count()),
                new Count("Week pass", live.stream().filter(b -> b.getDays() == 7).count()),
                new Count("Month pass", live.stream().filter(b -> b.getDays() == 30).count()));

        // zone occupancy today (any slot)
        List<Booking> todayActive = bookings.findCovering(List.of(lib.getId()), today.toString()).stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED).toList();
        Map<Long, String> seatZone = new HashMap<>();
        Map<String, Long> seatsPerZone = new LinkedHashMap<>();
        for (Seat s : seats.findByLibraryIdOrderByIdAsc(lib.getId())) {
            if (!s.isActive()) continue;
            seatZone.put(s.getId(), s.getZone());
            seatsPerZone.merge(s.getZone(), 1L, Long::sum);
        }
        Map<String, Long> bookedPerZone = todayActive.stream().map(b -> seatZone.get(b.getSeatId())).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(z -> z, Collectors.counting()));
        List<ZoneOccupancy> zones = seatsPerZone.entrySet().stream().map(e -> {
            long booked = Math.min(e.getValue(), bookedPerZone.getOrDefault(e.getKey(), 0L));
            return new ZoneOccupancy(e.getKey(), e.getValue(), booked, (int) (booked * 100 / Math.max(1, e.getValue())));
        }).toList();

        List<Booking> past = recent.stream().filter(b -> b.getEndDate().compareTo(today.toString()) < 0).toList();
        long showed = past.stream().filter(b -> b.getStatus() == BookingStatus.COMPLETED || b.getStatus() == BookingStatus.CHECKED_IN).count();
        long pastNotCancelled = past.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).count();
        int checkInRate = pastNotCancelled == 0 ? 0 : (int) (showed * 100 / pastNotCancelled);
        int cancelRate = recent.isEmpty() ? 0 : (int) (recent.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count() * 100 / recent.size());
        Map<String, Long> perStudent = live.stream().collect(Collectors.groupingBy(Booking::getConsumerId, Collectors.counting()));
        long repeat = perStudent.values().stream().filter(n -> n >= 2).count();
        RatingStats r = reviews.stats(lib.getId());

        List<String> tips = new ArrayList<>();
        bySlot.stream().findFirst().ifPresent(top -> {
            if (lib.getPeakPercent() == 0 && top.value() >= 5) {
                tips.add(top.label() + " is your busiest slot. Try +10% peak pricing for it in Pricing.");
            }
        });
        if (byPlan.get(1).value() + byPlan.get(2).value() == 0 && live.size() >= 5) {
            tips.add("Nobody has bought a pass yet. A bigger month-pass discount (25%) turns regulars into monthly members.");
        }
        if (cancelRate >= 25) tips.add("Many bookings get cancelled. A coupon for the next visit can win them back.");
        if (checkInRate > 0 && checkInRate < 70) tips.add("Some students don't show up. Remind them in your house rules that unused seats are released.");
        if (r.count() == 0) tips.add("No reviews yet. Ask happy students to rate their visit from their ticket.");
        if (tips.isEmpty()) tips.add("Things look healthy. Keep replying to reviews - it builds trust.");
        return new Insights(daily, bySlot, byPlan, zones, checkInRate, cancelRate, perStudent.size(), repeat, r.avg(), r.count(), tips);
    }

    private Library myLibrary(Long ownerId) {
        return libraries.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("Add your library first"));
    }

    private static int sum(List<Booking> list) {
        return list.stream().mapToInt(Booking::getAmount).sum();
    }
}

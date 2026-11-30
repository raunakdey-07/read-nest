package com.readnest.booking;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Plain booking rules with NO Spring or database code, so they are easy to unit-test
 * (see src/test/.../BookingRulesTest.java).
 */
public final class BookingRules {

    private BookingRules() {}

    /** A day is split into 3 parts. FULL_DAY holds all three, so it clashes with every other slot. */
    public static List<String> partsOf(Slot slot) {
        return switch (slot) {
            case MORNING -> List.of("M");
            case AFTERNOON -> List.of("A");
            case EVENING -> List.of("E");
            case FULL_DAY -> List.of("M", "A", "E");
        };
    }

    /** Every (date, part) a booking occupies, e.g. a 7-day evening pass = 7 holds. */
    public static List<String[]> holds(LocalDate start, int days, Slot slot) {
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            String d = start.plusDays(i).toString();
            for (String p : partsOf(slot)) out.add(new String[]{d, p});
        }
        return out;
    }

    /**
     * Price for ONE day = hourly rate x hours x seat multiplier.
     * Full-day slot gets 20% off; the owner's peak slot and weekends can cost a little more.
     */
    public static int dayPrice(int pricePerHour, Slot slot, double seatMultiplier, String peakSlot, int peakPercent,
                               int weekendPercent, LocalDate day) {
        double p = pricePerHour * slot.hours() * seatMultiplier;
        if (slot == Slot.FULL_DAY) p *= 0.8;
        if (slot.name().equals(peakSlot)) p *= 1 + peakPercent / 100.0;
        DayOfWeek dow = day.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) p *= 1 + weekendPercent / 100.0;
        return (int) Math.round(p);
    }

    /**
     * Refund % for a cancelled booking:
     *  - not started yet: 6h+ before start = 100%, 2-6h = 50%, less = 0%
     *  - a week / month pass that already started: the unused days after today
     */
    public static int refundPercent(LocalDate start, int startHour, int days, LocalDate end, LocalDateTime now) {
        double hoursLeft = ChronoUnit.MINUTES.between(now, start.atTime(startHour, 0)) / 60.0;
        if (hoursLeft > 0 || days == 1) return hoursLeft >= 6 ? 100 : hoursLeft >= 2 ? 50 : 0;
        long unused = ChronoUnit.DAYS.between(now.toLocalDate(), end);
        return (int) Math.max(0, unused * 100 / days);
    }
}

package com.readnest.booking;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Prices, refunds and seat holds - the money and double-booking rules. */
class BookingRulesTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    private static final LocalDate SATURDAY = LocalDate.of(2026, 11, 28);

    @Test
    @DisplayName("TC-BKG-025 · Evening price = rate x hours")
    void eveningPriceIsRateTimesHours() {
        assertEquals(250, BookingRules.dayPrice(50, Slot.EVENING, 1.0, "EVENING", 0, 0, MONDAY));
    }

    @Test
    @DisplayName("TC-BKG-009 · Full day gets 20% off")
    void fullDayGetsTwentyPercentOff() {
        // 50 x 16 h = 800, minus 20% = 640
        assertEquals(640, BookingRules.dayPrice(50, Slot.FULL_DAY, 1.0, "EVENING", 0, 0, MONDAY));
    }

    @Test
    @DisplayName("TC-BKG-011 / TC-BKG-012 · Peak slot and weekend add their percent")
    void peakSlotAndWeekendAddTheirPercent() {
        assertEquals(275, BookingRules.dayPrice(50, Slot.EVENING, 1.0, "EVENING", 10, 0, MONDAY));
        assertEquals(300, BookingRules.dayPrice(50, Slot.MORNING, 1.0, "EVENING", 10, 0, MONDAY));          // morning is not peak
        assertEquals(289, BookingRules.dayPrice(50, Slot.EVENING, 1.0, "EVENING", 10, 5, SATURDAY));         // 250 x 1.1 x 1.05
    }

    @Test
    @DisplayName("TC-BKG-010 · Seat multiplier raises the price")
    void cubicleMultiplierRaisesPrice() {
        assertEquals(375, BookingRules.dayPrice(50, Slot.EVENING, 1.5, "EVENING", 0, 0, MONDAY));
    }

    @Test
    @DisplayName("TC-BKG-023 · Full day holds all three parts (clashes with every slot)")
    void fullDayHoldsAllThreePartsSoItClashesWithEverySlot() {
        assertEquals(List.of("M", "A", "E"), BookingRules.partsOf(Slot.FULL_DAY));
        assertEquals(List.of("E"), BookingRules.partsOf(Slot.EVENING));
    }

    @Test
    @DisplayName("TC-DB-005 · Week pass creates one hold per day")
    void weekPassCreatesOneHoldPerDay() {
        List<String[]> h = BookingRules.holds(MONDAY, 7, Slot.EVENING);
        assertEquals(7, h.size());
        assertEquals("2026-11-23", h.get(0)[0]);
        assertEquals("2026-11-29", h.get(6)[0]);
        assertEquals(21, BookingRules.holds(MONDAY, 7, Slot.FULL_DAY).size());
    }

    @Test
    @DisplayName("TC-CAN-001 · 100% refund 6+ hours before")
    void refundIsFullSixHoursBefore() {
        LocalDateTime now = MONDAY.atTime(9, 0);                    // evening starts 17:00 -> 8 h left
        assertEquals(100, BookingRules.refundPercent(MONDAY, 17, 1, MONDAY, now));
    }

    @Test
    @DisplayName("TC-CAN-002 · 50% refund 2-6 hours before")
    void refundIsHalfBetweenTwoAndSixHours() {
        assertEquals(50, BookingRules.refundPercent(MONDAY, 17, 1, MONDAY, MONDAY.atTime(13, 0)));
    }

    @Test
    @DisplayName("TC-CAN-003 · No refund in the last 2 hours or after start")
    void noRefundInTheLastTwoHoursOrAfterStart() {
        assertEquals(0, BookingRules.refundPercent(MONDAY, 17, 1, MONDAY, MONDAY.atTime(16, 0)));
        assertEquals(0, BookingRules.refundPercent(MONDAY, 17, 1, MONDAY, MONDAY.atTime(18, 0)));
    }

    @Test
    @DisplayName("TC-CAN-005 · Started pass refunds unused days")
    void startedPassRefundsUnusedDays() {
        // 7-day pass from Monday, cancelled on Wednesday evening: Thu..Sun = 4 unused days -> 4/7 = 57%
        LocalDate end = MONDAY.plusDays(6);
        assertEquals(57, BookingRules.refundPercent(MONDAY, 17, 7, end, MONDAY.plusDays(2).atTime(20, 0)));
    }
}

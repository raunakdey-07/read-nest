package com.readnest.booking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public final class BookingDtos {

    private BookingDtos() {}

    /**
     * Used for both POST /api/bookings and POST /api/bookings/quote.
     * days: 1 (single day), 7 (week pass) or 30 (month pass). Same seat + slot every day.
     */
    public record CreateBookingRequest(
            @NotNull Long libraryId,
            @NotNull Long seatId,
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}") String date,
            @NotNull Slot slot,
            String paymentMode,
            Integer days,
            String couponCode) {}

    /** Price breakdown shown before paying. couponError is set when the code can't be used. */
    public record Quote(int perDay, int days, int gross, int planPercent, int planDiscount,
                        String couponCode, int couponDiscount, String couponError, int total, String endDate) {}

    public record BookingView(
            Long id, String code, Long libraryId, String libraryName, String libraryAddress,
            double lat, double lng, Long seatId, String seatLabel, String date, String slot,
            String slotLabel, int startHour, int endHour, int amount, String status, String paymentMode,
            long createdAt, Long checkedInAt, Integer refundAmount, String consumerName,
            boolean paid, String libraryUpiId,
            int days, String endDate, int baseAmount, int discount, String couponCode, boolean reviewed,
            String libraryPhone) {}

    /** Live state of one seat for the owner's layout: FREE, BOOKED, CHECKED_IN or OFF. */
    public record SeatStatusView(Long id, String label, String type, double priceMultiplier, boolean active,
                                 String status, String consumerName, String code, String slotLabel, String zone) {}

    public record CancelResult(BookingView booking, int refundPercent, int refundAmount) {}

    /** code = the scanned desk QR text or the 6 characters printed under it */
    public record SelfCheckInRequest(@NotNull Double lat, @NotNull Double lng, @NotBlank String code) {}
}

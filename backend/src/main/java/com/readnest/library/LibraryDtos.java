package com.readnest.library;

import jakarta.validation.constraints.*;

import java.util.List;

public final class LibraryDtos {

    private LibraryDtos() {}

    /** What a librarian sends to create or edit a library. */
    public record LibraryRequest(
            @NotBlank @Size(max = 80) String name,
            @Size(max = 2000) String description,
            @NotBlank String address,
            @NotBlank String city,
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
            @Min(1) @Max(5000) int pricePerHour,
            String openTime,
            String closeTime,
            boolean open24x7,
            List<String> amenities,
            String phone,
            @Size(max = 500) @Pattern(regexp = "^$|https?://.+", message = "must start with http:// or https://") String tourUrl,
            @Min(0) @Max(60) Integer weekDiscount,
            @Min(0) @Max(70) Integer monthDiscount,
            @Size(max = 2000) String rules,
            @Min(0) @Max(50) Integer peakPercent,
            @Pattern(regexp = "^$|MORNING|AFTERNOON|EVENING") String peakSlot,
            @Min(0) @Max(50) Integer weekendPercent) {}

    /** A photo or 360° image. url is ready to put in <img src>. */
    public record MediaView(Long id, String kind, String url) {}

    /** What the API returns for a library. distanceKm is only filled for "nearby" searches. */
    public record LibraryView(
            Long id, String name, String description, String address, String city,
            double lat, double lng, int pricePerHour, String openTime, String closeTime,
            boolean open24x7, List<String> amenities, String phone, String status,
            String rejectReason, Double distanceKm, long totalSeats, Long ownerId, String ownerName,
            List<MediaView> media, String coverUrl, String tourUrl,
            String upiId, boolean hasUpiQr, String kycStatus,
            int weekDiscount, int monthDiscount, String rules,
            Double rating, long reviewCount, List<String> seatTypes,
            int peakPercent, String peakSlot, int weekendPercent, int commissionPercent, int boost,
            List<String> zones) {}

    public record SeatView(Long id, String label, String type, double priceMultiplier, boolean active, boolean booked,
                           String zone) {}

    /** Free seats per zone for one date + slot (shown on the library page). */
    public record ZoneLive(String zone, long total, long free) {}

    public record ClosureView(Long id, String date, String reason) {}

    public record ClosureRequest(@NotBlank @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}") String date, @Size(max = 80) String reason) {}

    /** Change many seats at once: any field left null is not changed. */
    public record SeatBulkRequest(@NotEmpty List<Long> seatIds, Boolean active, @Size(max = 40) String zone,
                                  SeatType type, @DecimalMin("0.5") @DecimalMax("3.0") Double priceMultiplier) {}

    /** Quickly create a grid of seats, e.g. rows A..D x 6 seats. */
    public record GenerateSeatsRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z]") String rowStart,
            @Min(1) @Max(20) int rows,
            @Min(1) @Max(20) int cols,
            @NotNull SeatType type,
            Double priceMultiplier,
            @Size(max = 40) String zone) {}

    public record SeatUpdateRequest(Boolean active, @Size(max = 40) String zone, SeatType type,
                                    @DecimalMin("0.5") @DecimalMax("3.0") Double priceMultiplier) {}
}

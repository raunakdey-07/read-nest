package com.readnest.admin;

import jakarta.validation.constraints.NotNull;

public final class AdminDtos {

    private AdminDtos() {}

    public record AdminStats(
            long consumers,          // from MongoDB
            long librarians,         // from SQLite
            long admins,             // from SQLite
            long librariesApproved,
            long librariesPending,
            long librariesRejected,
            long bookings,
            long revenue,
            long openTickets) {}     // support tickets not yet resolved (MongoDB)

    /** One row in the admin's user list. "store" tells you which database the user is in. */
    public record UserRow(String id, String role, String name, String email, String city,
                          boolean active, long createdAt, String store) {}

    public record RejectRequest(String reason) {}

    public record ActiveRequest(@NotNull Boolean active) {}

    public record OwnerStats(long libraries, long approvedLibraries, long totalSeats,
                             long bookingsToday, long checkedInNow, long revenueToday, int occupancyPercent,
                             Double rating, long reviewCount) {}
}

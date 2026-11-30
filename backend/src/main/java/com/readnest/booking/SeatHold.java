package com.readnest.booking;

import jakarta.persistence.*;

/**
 * DATABASE-LEVEL double-booking protection.
 * One row per seat + day + part of day (M = morning, A = afternoon, E = evening). The UNIQUE constraint means
 * the database itself refuses a second booking for the same seat at the same time, even if two requests
 * arrive at the same millisecond or the Java check has a bug. Works the same on SQLite and PostgreSQL.
 */
@Entity
@Table(name = "seat_holds", uniqueConstraints = @UniqueConstraint(name = "uk_seat_day_part", columnNames = {"seatId", "date", "part"}))
public class SeatHold {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long seatId;

    @Column(nullable = false)
    private String date;

    @Column(nullable = false, length = 1)
    private String part;

    @Column(nullable = false)
    private Long bookingId;

    public SeatHold() {}

    public SeatHold(Long seatId, String date, String part, Long bookingId) {
        this.seatId = seatId;
        this.date = date;
        this.part = part;
        this.bookingId = bookingId;
    }

    public Long getId() { return id; }
    public Long getSeatId() { return seatId; }
    public String getDate() { return date; }
    public String getPart() { return part; }
    public Long getBookingId() { return bookingId; }
}

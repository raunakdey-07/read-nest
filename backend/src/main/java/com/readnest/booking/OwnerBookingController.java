package com.readnest.booking;

import com.readnest.booking.BookingDtos.BookingView;
import com.readnest.common.AuthUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Librarian: see bookings for my libraries and check students in/out by their booking code. */
@RestController
@RequestMapping("/api/owner/bookings")
public class OwnerBookingController {

    private final BookingService service;

    public OwnerBookingController(BookingService service) {
        this.service = service;
    }

    /** GET /api/owner/bookings?date=2026-11-03  (no date = latest 50) */
    @GetMapping
    public List<BookingView> list(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String date) {
        return service.forOwner(me.staffId(), date);
    }

    @PostMapping("/{code}/check-in")
    public BookingView checkIn(@AuthenticationPrincipal AuthUser me, @PathVariable String code) {
        return service.checkIn(me.staffId(), code);
    }

    @PostMapping("/{code}/mark-paid")
    public BookingView markPaid(@AuthenticationPrincipal AuthUser me, @PathVariable String code) {
        return service.markPaid(me.staffId(), code);
    }

    @PostMapping("/{code}/check-out")
    public BookingView checkOut(@AuthenticationPrincipal AuthUser me, @PathVariable String code) {
        return service.checkOut(me.staffId(), code);
    }
}

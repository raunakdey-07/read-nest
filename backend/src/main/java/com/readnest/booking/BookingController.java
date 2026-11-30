package com.readnest.booking;

import com.readnest.booking.BookingDtos.*;
import com.readnest.common.AuthUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Consumer-only booking endpoints. */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @PostMapping
    public BookingView create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateBookingRequest r) {
        return service.create(me, r);
    }

    /** Price breakdown (plan discount + coupon) before booking. Saves nothing. */
    @PostMapping("/quote")
    public Quote quote(@Valid @RequestBody CreateBookingRequest r) {
        return service.quote(r);
    }

    @GetMapping("/mine")
    public List<BookingView> mine(@AuthenticationPrincipal AuthUser me) {
        return service.mine(me);
    }

    @PostMapping("/{id}/cancel")
    public CancelResult cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.cancel(me, id);
    }

    /** Check in from the phone when you are at the library (GPS within 300 m). */
    @PostMapping("/{id}/self-check-in")
    public BookingView selfCheckIn(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                   @Valid @RequestBody SelfCheckInRequest r) {
        return service.selfCheckIn(me, id, r.lat(), r.lng(), r.code());
    }
}

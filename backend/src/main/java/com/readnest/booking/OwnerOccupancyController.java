package com.readnest.booking;

import com.readnest.booking.BookingDtos.SeatStatusView;
import com.readnest.common.AuthUser;
import com.readnest.library.LibraryDtos.SeatView;
import com.readnest.library.LibraryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Librarian: live seat layout.
 * GET /api/owner/libraries/5/occupancy?date=2026-11-03&slot=EVENING
 * -> every seat with FREE / BOOKED / CHECKED_IN / OFF and the student's name.
 */
@RestController
public class OwnerOccupancyController {

    private final BookingService service;
    private final LibraryService libraries;

    public OwnerOccupancyController(BookingService service, LibraryService libraries) {
        this.service = service;
        this.libraries = libraries;
    }

    /** Delete seats. Seats that were ever booked are only switched off, so old tickets stay valid. */
    @PostMapping("/api/owner/libraries/{id}/seats/delete")
    public List<SeatView> deleteSeats(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                      @RequestBody java.util.Map<String, List<Long>> body) {
        return libraries.deleteSeats(me.staffId(), id, body.getOrDefault("seatIds", List.of()), service::seatHasBookings);
    }

    @GetMapping("/api/owner/libraries/{id}/occupancy")
    public List<SeatStatusView> occupancy(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                          @RequestParam String date, @RequestParam Slot slot) {
        return service.occupancy(me.staffId(), id, date, slot);
    }
}

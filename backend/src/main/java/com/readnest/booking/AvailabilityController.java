package com.readnest.booking;

import com.readnest.library.LibraryDtos.SeatView;
import com.readnest.library.LibraryDtos.ZoneLive;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Public: which seats are free for a date + slot. GET /api/libraries/1/availability?date=2026-11-10&slot=EVENING&days=7 */
@RestController
public class AvailabilityController {

    private final BookingService service;

    public AvailabilityController(BookingService service) {
        this.service = service;
    }

    @GetMapping("/api/libraries/{id}/availability")
    public List<SeatView> availability(@PathVariable Long id, @RequestParam String date, @RequestParam Slot slot,
                                       @RequestParam(defaultValue = "1") int days) {
        return service.availability(id, date, slot, days);
    }

    /** GET /api/libraries/1/live?date=2026-11-03&slot=EVENING  -> free seats per zone */
    @GetMapping("/api/libraries/{id}/live")
    public List<ZoneLive> live(@PathVariable Long id, @RequestParam String date, @RequestParam Slot slot) {
        return service.liveByZone(id, date, slot);
    }
}

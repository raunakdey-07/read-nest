package com.readnest.library;

import com.readnest.library.LibraryDtos.ClosureView;
import com.readnest.library.LibraryDtos.LibraryView;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Public endpoints - anyone can browse approved libraries (no login needed). */
@RestController
@RequestMapping("/api/libraries")
public class LibraryController {

    private final LibraryService service;

    public LibraryController(LibraryService service) {
        this.service = service;
    }

    /** GET /api/libraries/nearby?lat=..&lng=..&radiusKm=10&q=silent */
    @GetMapping("/nearby")
    public List<LibraryView> nearby(@RequestParam(required = false) Double lat,
                                    @RequestParam(required = false) Double lng,
                                    @RequestParam(defaultValue = "10") double radiusKm,
                                    @RequestParam(required = false) String q) {
        return service.nearby(lat, lng, Math.min(Math.max(radiusKm, 0.5), 100), q);
    }

    /** GET /api/libraries/5 */
    @GetMapping("/{id}")
    public LibraryView get(@PathVariable Long id) {
        return service.getPublic(id);
    }

    /** GET /api/libraries/5/closures - upcoming closed days, so the date picker can grey them out */
    @GetMapping("/{id}/closures")
    public List<ClosureView> closures(@PathVariable Long id) {
        return service.upcomingClosures(id);
    }
}

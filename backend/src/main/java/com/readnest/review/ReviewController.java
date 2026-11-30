package com.readnest.review;

import com.readnest.common.AuthUser;
import com.readnest.review.ReviewDtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * GET  /api/libraries/{id}/reviews          public
 * POST /api/bookings/{id}/review            student (CONSUMER, via SecurityConfig /api/bookings/**)
 * GET  /api/owner/reviews                   librarian
 * POST /api/owner/reviews/{id}/reply        librarian
 */
@RestController
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @GetMapping("/api/libraries/{id}/reviews")
    public List<ReviewView> forLibrary(@PathVariable Long id) {
        return service.forLibrary(id);
    }

    @PostMapping("/api/bookings/{id}/review")
    public ReviewView create(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody ReviewRequest r) {
        return service.create(me, id, r);
    }

    @GetMapping("/api/owner/reviews")
    public List<ReviewView> mine(@AuthenticationPrincipal AuthUser me) {
        return service.forOwner(me.staffId());
    }

    @PostMapping("/api/owner/reviews/{id}/reply")
    public ReviewView reply(@AuthenticationPrincipal AuthUser me, @PathVariable String id, @Valid @RequestBody ReplyRequest r) {
        return service.reply(me.staffId(), id, r.text());
    }
}

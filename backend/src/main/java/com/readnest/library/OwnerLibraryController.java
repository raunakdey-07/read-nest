package com.readnest.library;

import com.readnest.common.AuthUser;
import com.readnest.library.LibraryDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/** Librarian-only endpoints (SecurityConfig allows /api/owner/** for LIBRARIAN). */
@RestController
@RequestMapping("/api/owner")
public class OwnerLibraryController {

    private final LibraryService service;

    public OwnerLibraryController(LibraryService service) {
        this.service = service;
    }

    @GetMapping("/libraries")
    public List<LibraryView> mine(@AuthenticationPrincipal AuthUser me) {
        return service.mine(me.staffId());
    }

    @GetMapping("/libraries/{id}")
    public LibraryView one(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.getOwned(me.staffId(), id);
    }

    @PostMapping("/libraries")
    public LibraryView create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody LibraryRequest r) {
        return service.create(me.staffId(), r);
    }

    @PutMapping("/libraries/{id}")
    public LibraryView update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                              @Valid @RequestBody LibraryRequest r) {
        return service.update(me.staffId(), id, r);
    }

    @GetMapping("/libraries/{id}/seats")
    public List<SeatView> seats(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.seatsOf(me.staffId(), id);
    }

    @PostMapping("/libraries/{id}/seats/generate")
    public List<SeatView> generate(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                   @Valid @RequestBody GenerateSeatsRequest r) {
        return service.generateSeats(me.staffId(), id, r);
    }

    @PatchMapping("/seats/{seatId}")
    public SeatView updateSeat(@AuthenticationPrincipal AuthUser me, @PathVariable Long seatId,
                               @Valid @RequestBody SeatUpdateRequest r) {
        return service.updateSeat(me.staffId(), seatId, r);
    }

    /** Upload one photo or 360° image: multipart form with "file" and "kind" (PHOTO or TOUR_360). */
    @PostMapping("/libraries/{id}/seats/bulk")
    public List<SeatView> bulk(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody SeatBulkRequest r) {
        return service.bulkUpdate(me.staffId(), id, r);
    }

    @GetMapping("/libraries/{id}/checkin-code")
    public LibraryService.CheckinCodeView checkinCode(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.checkinCode(me.staffId(), id);
    }

    @PostMapping("/libraries/{id}/checkin-code/rotate")
    public LibraryService.CheckinCodeView rotate(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.rotateCheckinCode(me.staffId(), id);
    }

    @GetMapping("/libraries/{id}/closures")
    public List<ClosureView> closures(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.owned(me.staffId(), id);
        return service.upcomingClosures(id);
    }

    @PostMapping("/libraries/{id}/closures")
    public ClosureView addClosure(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody ClosureRequest r) {
        return service.addClosure(me.staffId(), id, r);
    }

    @DeleteMapping("/closures/{closureId}")
    public Map<String, Object> deleteClosure(@AuthenticationPrincipal AuthUser me, @PathVariable Long closureId) {
        service.deleteClosure(me.staffId(), closureId);
        return Map.of("ok", true);
    }

    @PostMapping(value = "/libraries/{id}/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MediaView upload(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                            @RequestParam MediaKind kind, @RequestParam MultipartFile file) {
        return service.addMedia(me.staffId(), id, kind, file);
    }

    @DeleteMapping("/media/{mediaId}")
    public Map<String, Object> deleteMedia(@AuthenticationPrincipal AuthUser me, @PathVariable Long mediaId) {
        service.deleteMedia(me.staffId(), mediaId);
        return Map.of("ok", true);
    }
}

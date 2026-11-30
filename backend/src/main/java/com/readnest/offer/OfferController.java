package com.readnest.offer;

import com.readnest.common.AuthUser;
import com.readnest.offer.OfferService.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * GET    /api/libraries/{id}/offers     public
 * GET    /api/owner/offers              librarian: my coupons
 * POST   /api/owner/offers              create
 * PUT    /api/owner/offers/{id}         edit / switch on-off
 * DELETE /api/owner/offers/{id}
 */
@RestController
public class OfferController {

    private final OfferService service;

    public OfferController(OfferService service) {
        this.service = service;
    }

    @GetMapping("/api/libraries/{id}/offers")
    public List<CouponView> publicOffers(@PathVariable Long id) {
        return service.publicOffers(id);
    }

    @GetMapping("/api/owner/offers")
    public List<CouponView> mine(@AuthenticationPrincipal AuthUser me) {
        return service.mine(me.staffId());
    }

    @PostMapping("/api/owner/offers")
    public CouponView create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CouponRequest r) {
        return service.create(me.staffId(), r);
    }

    @PutMapping("/api/owner/offers/{id}")
    public CouponView update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody CouponRequest r) {
        return service.update(me.staffId(), id, r);
    }

    @DeleteMapping("/api/owner/offers/{id}")
    public void delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.delete(me.staffId(), id);
    }
}

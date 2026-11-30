package com.readnest.offer;

import com.readnest.common.ApiException;
import com.readnest.library.Library;
import com.readnest.library.LibraryRepository;
import com.readnest.library.LibraryStatus;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/** Librarians create coupon codes; students apply them while booking. */
@Service
public class OfferService {

    public record CouponRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9]{3,15}", message = "3-15 letters or digits") String code,
            @Size(max = 60) String title,
            @Min(1) @Max(90) int percent,
            @Min(0) int maxDiscount,
            @Min(0) int minAmount,
            @Pattern(regexp = "^$|\\d{4}-\\d{2}-\\d{2}") String validUntil,
            Boolean active) {}

    public record CouponView(Long id, String code, String title, int percent, int maxDiscount, int minAmount,
                             boolean active, String validUntil, int usedCount, boolean expired) {}

    /** Result of trying a coupon on an amount. error is set when it can't be used. */
    public record Applied(Coupon coupon, int discount, String error) {}

    private final CouponRepository coupons;
    private final LibraryRepository libraries;

    public OfferService(CouponRepository coupons, LibraryRepository libraries) {
        this.coupons = coupons;
        this.libraries = libraries;
    }

    // ---------- public ----------

    /** Coupons a student can see on the library page (active and not expired). */
    public List<CouponView> publicOffers(Long libraryId) {
        Library l = libraries.findById(libraryId).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (l.getStatus() != LibraryStatus.APPROVED) return List.of();
        return coupons.findByLibraryIdOrderByCreatedAtDesc(libraryId).stream()
                .filter(c -> c.isActive() && !expired(c)).map(this::toView).toList();
    }

    /** Works out the coupon discount for an amount. Never throws - the booking screen shows the error. */
    public Applied apply(Long libraryId, String code, int amount) {
        if (code == null || code.isBlank()) return new Applied(null, 0, null);
        Coupon c = coupons.findByLibraryIdAndCode(libraryId, code.trim().toUpperCase()).orElse(null);
        if (c == null || !c.isActive()) return new Applied(null, 0, "This coupon code is not valid here");
        if (expired(c)) return new Applied(null, 0, "This coupon has expired");
        if (amount < c.getMinAmount()) return new Applied(null, 0, "Minimum booking amount for this coupon is ₹" + c.getMinAmount());
        int d = (int) Math.round(amount * c.getPercent() / 100.0);
        if (c.getMaxDiscount() > 0) d = Math.min(d, c.getMaxDiscount());
        return new Applied(c, d, null);
    }

    @org.springframework.transaction.annotation.Transactional
    public void markUsed(Coupon c) {
        coupons.incrementUsed(c.getId());
        c.setUsedCount(c.getUsedCount() + 1);   // keep the object in memory in step
    }

    // ---------- owner (works on the owner's single library) ----------

    public List<CouponView> mine(Long ownerId) {
        return coupons.findByLibraryIdOrderByCreatedAtDesc(myLibrary(ownerId).getId()).stream().map(this::toView).toList();
    }

    public CouponView create(Long ownerId, CouponRequest r) {
        Library l = myLibrary(ownerId);
        String code = r.code().trim().toUpperCase();
        if (coupons.existsByLibraryIdAndCode(l.getId(), code)) throw ApiException.conflict("You already have a coupon " + code);
        Coupon c = new Coupon();
        c.setLibraryId(l.getId());
        c.setCode(code);
        applyFields(c, r);
        return toView(coupons.save(c));
    }

    public CouponView update(Long ownerId, Long id, CouponRequest r) {
        Coupon c = owned(ownerId, id);
        applyFields(c, r);
        return toView(coupons.save(c));
    }

    public void delete(Long ownerId, Long id) {
        coupons.delete(owned(ownerId, id));
    }

    private void applyFields(Coupon c, CouponRequest r) {
        c.setTitle(r.title() == null || r.title().isBlank() ? r.percent() + "% off" : r.title().trim());
        c.setPercent(r.percent());
        c.setMaxDiscount(r.maxDiscount());
        c.setMinAmount(r.minAmount());
        c.setValidUntil(r.validUntil() == null || r.validUntil().isBlank() ? null : r.validUntil());
        if (r.active() != null) c.setActive(r.active());
    }

    private Coupon owned(Long ownerId, Long id) {
        Coupon c = coupons.findById(id).orElseThrow(() -> ApiException.notFound("Coupon not found"));
        if (!c.getLibraryId().equals(myLibrary(ownerId).getId())) throw ApiException.forbidden("Not your coupon");
        return c;
    }

    private Library myLibrary(Long ownerId) {
        return libraries.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("Add your library first"));
    }

    private static boolean expired(Coupon c) {
        return c.getValidUntil() != null && LocalDate.parse(c.getValidUntil()).isBefore(LocalDate.now());
    }

    private CouponView toView(Coupon c) {
        return new CouponView(c.getId(), c.getCode(), c.getTitle(), c.getPercent(), c.getMaxDiscount(), c.getMinAmount(),
                c.isActive(), c.getValidUntil(), c.getUsedCount(), expired(c));
    }
}

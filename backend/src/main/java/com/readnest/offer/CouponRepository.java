package com.readnest.offer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CouponRepository extends JpaRepository<Coupon, Long> {
    /** +1 in the database itself, so two bookings at the same moment both count (no lost update). */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update Coupon c set c.usedCount = c.usedCount + 1 where c.id = :id")
    int incrementUsed(@org.springframework.data.repository.query.Param("id") Long id);

    List<Coupon> findByLibraryIdOrderByCreatedAtDesc(Long libraryId);
    Optional<Coupon> findByLibraryIdAndCode(Long libraryId, String code);
    boolean existsByLibraryIdAndCode(Long libraryId, String code);
}

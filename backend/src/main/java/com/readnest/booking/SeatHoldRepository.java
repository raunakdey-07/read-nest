package com.readnest.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface SeatHoldRepository extends JpaRepository<SeatHold, Long> {

    boolean existsByBookingId(Long bookingId);

    @Modifying
    @Transactional
    @Query("delete from SeatHold h where h.bookingId = :bookingId")
    int releaseBooking(@Param("bookingId") Long bookingId);
}

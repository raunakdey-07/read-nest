package com.readnest.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsBySeatId(Long seatId);

    List<Booking> findByPaymentModeAndPaidFalseAndStatusAndCreatedAtLessThan(String paymentMode, BookingStatus status, long before);

    List<Booking> findByLibraryIdInAndCreatedAtGreaterThanEqual(Collection<Long> libraryIds, long since);

    List<Booking> findByCreatedAtGreaterThanEqual(long since);

    List<Booking> findTop300ByOrderByCreatedAtDesc();

    List<Booking> findByStatusAndRefundedAtIsNullAndRefundAmountGreaterThanOrderByCancelledAtDesc(BookingStatus status, Integer amount);

    List<Booking> findByConsumerIdOrderByCreatedAtDesc(String consumerId);

    List<Booking> findByLibraryIdAndDateAndStatusIn(Long libraryId, String date, Collection<BookingStatus> statuses);

    List<Booking> findByLibraryIdInAndDateOrderByCreatedAtDesc(Collection<Long> libraryIds, String date);

    List<Booking> findTop50ByLibraryIdInOrderByCreatedAtDesc(Collection<Long> libraryIds);

    /** Bookings whose date range [date, endDate] overlaps [from, to]. */
    @Query("select b from Booking b where b.libraryId = :lib and b.status in :statuses and b.date <= :to and b.endDate >= :from")
    List<Booking> findOverlapping(@Param("lib") Long libraryId, @Param("statuses") Collection<BookingStatus> statuses,
                                  @Param("from") String from, @Param("to") String to);

    /** Every booking (any status) of these libraries that covers this day. */
    @Query("select b from Booking b where b.libraryId in :libs and b.date <= :day and b.endDate >= :day order by b.createdAt desc")
    List<Booking> findCovering(@Param("libs") Collection<Long> libraryIds, @Param("day") String day);

    /** Bookings made before passes existed have no endDate - give them endDate = date (runs at startup). */
    @Modifying
    @Transactional
    @Query("update Booking b set b.endDate = b.date where b.endDate is null")
    int backfillEndDate();

    /** Active bookings that still run today or later but have no seat holds (start-up repair, SchemaUpgrades). */
    @Query("select b from Booking b where b.status in :statuses and b.endDate >= :today"
            + " and not exists (select h.id from SeatHold h where h.bookingId = b.id)")
    List<Booking> findActiveWithoutHolds(@Param("statuses") Collection<BookingStatus> statuses, @Param("today") String today);

    @Query("select coalesce(sum(b.amount), 0) from Booking b where b.status <> :excluded")
    Long sumAmountExcluding(@Param("excluded") BookingStatus excluded);
}

package com.readnest.library;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    List<Seat> findByLibraryIdOrderByIdAsc(Long libraryId);
    long countByLibraryIdAndActiveTrue(Long libraryId);
    long countByLibraryIdInAndActiveTrue(Collection<Long> libraryIds);
    boolean existsByLibraryIdAndLabel(Long libraryId, String label);

    /** Which kinds of seats a library has (for the "Cubicle" / "Women only" filters). */
    @Query("select distinct s.type from Seat s where s.libraryId = :lib and s.active = true")
    List<SeatType> activeTypes(@Param("lib") Long libraryId);

    /** Zone names in this library, e.g. "Silent hall", "Private cubicles" (seats without a zone are "Main hall"). */
    @Query("select distinct coalesce(s.zone, 'Main hall') from Seat s where s.libraryId = :lib and s.active = true")
    List<String> zones(@Param("lib") Long libraryId);
}

package com.readnest.library;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface LibraryRepository extends JpaRepository<Library, Long> {

    List<Library> findByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    List<Library> findByStatusOrderByCreatedAtDesc(LibraryStatus status);

    long countByStatus(LibraryStatus status);

    /** Rough square around the user. We then compute the exact distance in Java. */
    @Query("""
           select l from Library l
           where l.status = :status
             and l.lat between :minLat and :maxLat
             and l.lng between :minLng and :maxLng
           """)
    List<Library> findInBox(@Param("status") LibraryStatus status,
                            @Param("minLat") double minLat, @Param("maxLat") double maxLat,
                            @Param("minLng") double minLng, @Param("maxLng") double maxLng);

    /** Direct search by name, city or address (any distance). */
    @Query("""
           select l from Library l
           where l.status = :status
             and (lower(l.name) like lower(concat('%', :q, '%'))
               or lower(l.city) like lower(concat('%', :q, '%'))
               or lower(l.address) like lower(concat('%', :q, '%')))
           """)
    List<Library> search(@Param("status") LibraryStatus status, @Param("q") String q);
}

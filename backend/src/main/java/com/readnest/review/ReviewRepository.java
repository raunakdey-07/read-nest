package com.readnest.review;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface ReviewRepository extends MongoRepository<Review, String> {
    List<Review> findByLibraryIdOrderByCreatedAtDesc(Long libraryId);
    List<Review> findByLibraryIdInOrderByCreatedAtDesc(Collection<Long> libraryIds);
    List<Review> findByBookingIdIn(Collection<Long> bookingIds);
    boolean existsByBookingId(Long bookingId);
    List<Review> findByConsumerId(String consumerId);
}

package com.readnest.review;

import com.readnest.booking.Booking;
import com.readnest.booking.BookingRepository;
import com.readnest.booking.BookingStatus;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.library.Library;
import com.readnest.library.LibraryRepository;
import com.readnest.notification.NotificationService;
import com.readnest.review.ReviewDtos.*;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reviews live in MongoDB, but the library and booking they talk about live in SQLite.
 * This service checks the SQLite side (did this student really visit?) before saving to Mongo.
 */
@Service
public class ReviewService {

    private final ReviewRepository reviews;
    private final MongoTemplate mongo;
    private final BookingRepository bookings;
    private final LibraryRepository libraries;
    private final NotificationService notify;

    public ReviewService(ReviewRepository reviews, MongoTemplate mongo, BookingRepository bookings,
                         LibraryRepository libraries, NotificationService notify) {
        this.reviews = reviews;
        this.mongo = mongo;
        this.bookings = bookings;
        this.libraries = libraries;
        this.notify = notify;
    }

    /** Student reviews a booking they checked in to (or completed). One review per booking. */
    public ReviewView create(AuthUser me, Long bookingId, ReviewRequest r) {
        Booking b = bookings.findById(bookingId)
                .filter(x -> x.getConsumerId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Booking not found"));
        if (b.getStatus() != BookingStatus.CHECKED_IN && b.getStatus() != BookingStatus.COMPLETED) {
            throw ApiException.badRequest("You can review a library after you have checked in there");
        }
        if (reviews.existsByBookingId(bookingId)) throw ApiException.conflict("You already reviewed this visit");

        Review rv = new Review();
        rv.setLibraryId(b.getLibraryId());
        rv.setBookingId(bookingId);
        rv.setConsumerId(me.id());
        rv.setConsumerName(me.name());
        rv.setRating(r.rating());
        rv.setText(r.text() == null ? "" : r.text().trim());
        rv = reviews.save(rv);

        Library l = libraries.findById(b.getLibraryId()).orElse(null);
        if (l != null) {
            notify.toLibrarian(l.getOwnerId(), "New " + r.rating() + "★ review",
                    me.name() + ": " + shorten(rv.getText()), "/o/reviews");
        }
        return toView(rv, l == null ? null : l.getName());
    }

    public List<ReviewView> forLibrary(Long libraryId) {
        String name = libraries.findById(libraryId).map(Library::getName).orElse(null);
        return reviews.findByLibraryIdOrderByCreatedAtDesc(libraryId).stream().map(r -> toView(r, name)).toList();
    }

    public List<ReviewView> forOwner(Long ownerId) {
        Map<Long, Library> libs = libraries.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .collect(Collectors.toMap(Library::getId, Function.identity()));
        if (libs.isEmpty()) return List.of();
        return reviews.findByLibraryIdInOrderByCreatedAtDesc(libs.keySet()).stream()
                .map(r -> toView(r, libs.get(r.getLibraryId()).getName())).toList();
    }

    public ReviewView reply(Long ownerId, String reviewId, String text) {
        Review r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review not found"));
        Library l = libraries.findById(r.getLibraryId()).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (!l.getOwnerId().equals(ownerId)) throw ApiException.forbidden("This review is not about your library");
        r.setReply(text.trim());
        r.setRepliedAt(System.currentTimeMillis());
        r = reviews.save(r);
        notify.toConsumer(r.getConsumerId(), l.getName() + " replied to your review", shorten(r.getReply()),
                "/c/library/" + l.getId());
        return toView(r, l.getName());
    }

    /** Booking ids (from this list) that already have a review - so the app can hide "Rate your visit". */
    public Set<Long> reviewedBookingIds(Collection<Long> bookingIds) {
        if (bookingIds.isEmpty()) return Set.of();
        return reviews.findByBookingIdIn(bookingIds).stream().map(Review::getBookingId).collect(Collectors.toSet());
    }

    /** Average rating + count for many libraries in ONE MongoDB aggregation query. */
    public Map<Long, RatingStats> stats(Collection<Long> libraryIds) {
        if (libraryIds.isEmpty()) return Map.of();
        try {
            return aggregateStats(libraryIds);
        } catch (Exception e) {      // MongoDB down? show libraries without ratings instead of failing
            return Map.of();
        }
    }

    private Map<Long, RatingStats> aggregateStats(Collection<Long> libraryIds) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("libraryId").in(libraryIds)),
                Aggregation.group("libraryId").avg("rating").as("avg").count().as("count"));
        Map<Long, RatingStats> out = new HashMap<>();
        for (Document d : mongo.aggregate(agg, Review.class, Document.class).getMappedResults()) {
            Number id = (Number) d.get("_id");
            Number avg = (Number) d.get("avg");
            Number count = (Number) d.get("count");
            out.put(id.longValue(), new RatingStats(Math.round(avg.doubleValue() * 10) / 10.0, count.longValue()));
        }
        return out;
    }

    public RatingStats stats(Long libraryId) {
        return stats(List.of(libraryId)).getOrDefault(libraryId, RatingStats.NONE);
    }

    private static String shorten(String s) {
        if (s == null || s.isBlank()) return "(no comment)";
        return s.length() > 90 ? s.substring(0, 87) + "..." : s;
    }

    private ReviewView toView(Review r, String libraryName) {
        return new ReviewView(r.getId(), r.getLibraryId(), libraryName, r.getConsumerName(), r.getRating(),
                r.getText(), r.getReply(), r.getRepliedAt(), r.getCreatedAt());
    }
}

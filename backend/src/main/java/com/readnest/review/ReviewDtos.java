package com.readnest.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ReviewDtos {

    private ReviewDtos() {}

    public record ReviewRequest(@Min(1) @Max(5) int rating, @Size(max = 1000) String text) {}

    public record ReplyRequest(@NotBlank @Size(max = 1000) String text) {}

    public record ReviewView(String id, Long libraryId, String libraryName, String consumerName, int rating,
                             String text, String reply, Long repliedAt, long createdAt) {}

    /** Average rating (one decimal) and number of reviews. avg is null when there are no reviews. */
    public record RatingStats(Double avg, long count) {
        public static final RatingStats NONE = new RatingStats(null, 0);
    }
}

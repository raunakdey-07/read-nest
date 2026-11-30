package com.readnest.review;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A student's rating + review of a library. Stored in MongoDB, collection "reviews".
 * One review per booking (bookingId is unique), and only after the student actually visited.
 */
@Document("reviews")
public class Review {

    @Id
    private String id;

    @Indexed
    private Long libraryId;            // SQLite Library.id

    @Indexed(unique = true)
    private Long bookingId;            // SQLite Booking.id

    @Indexed
    private String consumerId;         // Mongo Consumer.id
    private String consumerName;
    private int rating;                // 1..5
    private String text;
    private String reply;              // owner's reply
    private Long repliedAt;
    private long createdAt = System.currentTimeMillis();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Long getLibraryId() { return libraryId; }
    public void setLibraryId(Long libraryId) { this.libraryId = libraryId; }
    public Long getBookingId() { return bookingId; }
    public void setBookingId(Long bookingId) { this.bookingId = bookingId; }
    public String getConsumerId() { return consumerId; }
    public void setConsumerId(String consumerId) { this.consumerId = consumerId; }
    public String getConsumerName() { return consumerName; }
    public void setConsumerName(String consumerName) { this.consumerName = consumerName; }
    public int getRating() { return rating; }
    public void setRating(int rating) { this.rating = rating; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public String getReply() { return reply; }
    public void setReply(String reply) { this.reply = reply; }
    public Long getRepliedAt() { return repliedAt; }
    public void setRepliedAt(Long repliedAt) { this.repliedAt = repliedAt; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}

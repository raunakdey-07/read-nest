package com.readnest.notification;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * An in-app notification (the bell). Stored in MongoDB, collection "notifications".
 * recipient is "CONSUMER:<mongoId>", "LIBRARIAN:<sqliteId>" or "ADMIN" (shared by all admins).
 */
@Document("notifications")
public class Notification {

    @Id
    private String id;
    @Indexed
    private String recipient;
    private String title;
    private String body;
    private String link;          // page to open in the app, e.g. "/c/bookings/12"
    private boolean read;
    private long createdAt = System.currentTimeMillis();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getRecipient() { return recipient; }
    public void setRecipient(String recipient) { this.recipient = recipient; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getLink() { return link; }
    public void setLink(String link) { this.link = link; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}

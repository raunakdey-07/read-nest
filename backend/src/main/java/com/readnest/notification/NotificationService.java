package com.readnest.notification;

import com.readnest.common.AuthUser;
import com.readnest.common.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.List;

/** Sends and reads in-app notifications. A failed notification never breaks the main action. */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    public record NotificationView(String id, String title, String body, String link, boolean read, long createdAt) {}

    private final NotificationRepository repo;
    private final MongoTemplate mongo;

    public NotificationService(NotificationRepository repo, MongoTemplate mongo) {
        this.repo = repo;
        this.mongo = mongo;
    }

    public void toConsumer(String consumerId, String title, String body, String link) {
        send("CONSUMER:" + consumerId, title, body, link);
    }

    public void toLibrarian(Long ownerId, String title, String body, String link) {
        send("LIBRARIAN:" + ownerId, title, body, link);
    }

    public void toAdmins(String title, String body, String link) {
        send("ADMIN", title, body, link);
    }

    public List<NotificationView> mine(AuthUser me) {
        return repo.findTop50ByRecipientOrderByCreatedAtDesc(key(me)).stream()
                .map(n -> new NotificationView(n.getId(), n.getTitle(), n.getBody(), n.getLink(), n.isRead(), n.getCreatedAt()))
                .toList();
    }

    public long unread(AuthUser me) {
        return repo.countByRecipientAndReadFalse(key(me));
    }

    public void markAllRead(AuthUser me) {
        mongo.updateMulti(Query.query(Criteria.where("recipient").is(key(me)).and("read").is(false)),
                Update.update("read", true), Notification.class);
    }

    private static String key(AuthUser me) {
        return me.role() == Role.ADMIN ? "ADMIN" : me.role().name() + ":" + me.id();
    }

    private void send(String recipient, String title, String body, String link) {
        try {
            Notification n = new Notification();
            n.setRecipient(recipient);
            n.setTitle(title);
            n.setBody(body);
            n.setLink(link);
            repo.save(n);
        } catch (Exception e) {
            log.warn("Could not save notification for {}: {}", recipient, e.getMessage());
        }
    }
}

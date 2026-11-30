package com.readnest.notification;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface NotificationRepository extends MongoRepository<Notification, String> {
    List<Notification> findTop50ByRecipientOrderByCreatedAtDesc(String recipient);
    long countByRecipientAndReadFalse(String recipient);
}

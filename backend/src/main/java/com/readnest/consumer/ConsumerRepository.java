package com.readnest.consumer;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/** MongoDB repository. Same idea as the SQL one, but Spring talks to MongoDB instead. */
public interface ConsumerRepository extends MongoRepository<Consumer, String> {
    Optional<Consumer> findByEmail(String email);
    boolean existsByEmail(String email);
}

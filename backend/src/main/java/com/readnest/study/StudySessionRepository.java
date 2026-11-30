package com.readnest.study;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface StudySessionRepository extends MongoRepository<StudySession, String> {
    List<StudySession> findByConsumerIdAndDateGreaterThanEqual(String consumerId, String fromDate);
    List<StudySession> findTop10ByConsumerIdOrderByCreatedAtDesc(String consumerId);
    List<StudySession> findByConsumerId(String consumerId);
}

package com.readnest.support;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ComplaintRepository extends MongoRepository<Complaint, String> {
    List<Complaint> findByConsumerIdOrderByUpdatedAtDesc(String consumerId);
    List<Complaint> findAllByOrderByUpdatedAtDesc();
    List<Complaint> findByStatusOrderByUpdatedAtDesc(String status);
    long countByStatusNot(String status);
}

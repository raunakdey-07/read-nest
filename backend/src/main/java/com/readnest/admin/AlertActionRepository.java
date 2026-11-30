package com.readnest.admin;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface AlertActionRepository extends MongoRepository<AlertAction, String> {}

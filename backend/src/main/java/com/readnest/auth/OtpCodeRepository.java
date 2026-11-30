package com.readnest.auth;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface OtpCodeRepository extends MongoRepository<OtpCode, String> {}

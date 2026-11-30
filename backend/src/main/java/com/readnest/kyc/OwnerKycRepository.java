package com.readnest.kyc;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OwnerKycRepository extends JpaRepository<OwnerKyc, Long> {
    Optional<OwnerKyc> findByOwnerId(Long ownerId);
}

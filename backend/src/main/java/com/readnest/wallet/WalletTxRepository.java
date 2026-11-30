package com.readnest.wallet;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface WalletTxRepository extends MongoRepository<WalletTx, String> {
    List<WalletTx> findTop50ByConsumerIdOrderByCreatedAtDesc(String consumerId);

    List<WalletTx> findByConsumerIdAndBookingCodeAndType(String consumerId, String bookingCode, String type);
}

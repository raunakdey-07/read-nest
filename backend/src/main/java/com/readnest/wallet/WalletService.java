package com.readnest.wallet;

import com.readnest.common.ApiException;
import com.readnest.consumer.Consumer;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * ReadNest wallet. The balance lives on the student's MongoDB document (consumers.walletBalance) and
 * every change is ONE atomic MongoDB update, so two payments at the same moment can never overspend.
 * Top-up is in TEST MODE (no real money) until a payment gateway like Razorpay is connected.
 */
@Service
public class WalletService {

    public static final int MAX_TOPUP = 10_000;
    public static final int MAX_BALANCE = 50_000;

    public record WalletView(int balance, List<WalletTx> transactions) {}

    private final MongoTemplate mongo;
    private final WalletTxRepository txs;

    public WalletService(MongoTemplate mongo, WalletTxRepository txs) {
        this.mongo = mongo;
        this.txs = txs;
    }

    public WalletView view(String consumerId) {
        return new WalletView(balance(consumerId), txs.findTop50ByConsumerIdOrderByCreatedAtDesc(consumerId));
    }

    public int balance(String consumerId) {
        Consumer c = mongo.findById(consumerId, Consumer.class);
        return c == null ? 0 : c.getWalletBalance();
    }

    public WalletView topUp(String consumerId, int amount) {
        if (amount < 10 || amount > MAX_TOPUP) throw ApiException.badRequest("Add between ₹10 and ₹" + MAX_TOPUP);
        // the limit is part of the database update itself, so two top-ups at once can't pass it
        Query q = Query.query(Criteria.where("_id").is(consumerId).orOperator(
                Criteria.where("walletBalance").lte(MAX_BALANCE - amount),
                Criteria.where("walletBalance").exists(false)));     // older accounts made before the wallet existed
        Consumer after = mongo.findAndModify(q, new Update().inc("walletBalance", amount),
                FindAndModifyOptions.options().returnNew(true), Consumer.class);
        if (after == null) {
            if (mongo.findById(consumerId, Consumer.class) == null) throw ApiException.notFound("Account not found");
            throw ApiException.badRequest("Wallet can hold at most ₹" + MAX_BALANCE);
        }
        log(consumerId, "TOPUP", amount, after.getWalletBalance(), "Added money (test mode)", null);
        return view(consumerId);
    }

    /** Takes money only if the balance is enough - atomically. Returns false if not enough. */
    public boolean tryDebit(String consumerId, int amount, String note, String bookingCode) {
        Query q = Query.query(Criteria.where("_id").is(consumerId).and("walletBalance").gte(amount));
        Consumer after = mongo.findAndModify(q, new Update().inc("walletBalance", -amount),
                FindAndModifyOptions.options().returnNew(true), Consumer.class);
        if (after == null) return false;
        log(consumerId, "PAYMENT", -amount, after.getWalletBalance(), note, bookingCode);
        return true;
    }

    public void credit(String consumerId, int amount, String type, String note, String bookingCode) {
        if (amount <= 0) return;
        Consumer after = mongo.findAndModify(Query.query(Criteria.where("_id").is(consumerId)),
                new Update().inc("walletBalance", amount), FindAndModifyOptions.options().returnNew(true), Consumer.class);
        if (after == null) throw ApiException.notFound("Student not found");
        log(consumerId, type, amount, after.getWalletBalance(), note, bookingCode);
    }

    /** Cashback that was credited for this booking (0 if none). */
    public int cashbackFor(String consumerId, String bookingCode) {
        return txs.findByConsumerIdAndBookingCodeAndType(consumerId, bookingCode, "CASHBACK").stream().mapToInt(WalletTx::getAmount).sum();
    }

    private void log(String consumerId, String type, int amount, int balanceAfter, String note, String code) {
        WalletTx t = new WalletTx();
        t.setConsumerId(consumerId);
        t.setType(type);
        t.setAmount(amount);
        t.setBalanceAfter(balanceAfter);
        t.setNote(note);
        t.setBookingCode(code);
        txs.save(t);
    }
}

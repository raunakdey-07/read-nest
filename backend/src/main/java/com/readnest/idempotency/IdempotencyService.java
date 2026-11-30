package com.readnest.idempotency;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/** Stores and replays answers for Idempotency-Key requests (see IdempotencyFilter). */
@Service
public class IdempotencyService {

    public static final int MAX_BODY = 19_000;

    private final IdempotencyRepository repo;

    public IdempotencyService(IdempotencyRepository repo) {
        this.repo = repo;
    }

    public Optional<IdempotencyRecord> find(String id) {
        return repo.findById(id);
    }

    /**
     * Claims the key. False if another request with the same key got there first.
     * No @Transactional here on purpose: the insert runs in the repository's own transaction, so a duplicate key
     * fails cleanly and is caught below (inside one transaction it would spoil the whole transaction).
     */
    public boolean claim(String id, String requestHash) {
        IdempotencyRecord r = new IdempotencyRecord();
        r.setId(id);
        r.setRequestHash(requestHash);
        try {
            repo.saveAndFlush(r);
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;   // the same key arrived twice at the same moment (two servers or a double tap)
        } catch (DataAccessException e) {
            // SQLite reports a duplicate primary key as a general JDBC error, not as a constraint violation:
            // if the key is there now, another request claimed it first; anything else is a real error
            if (repo.existsById(id)) return false;
            throw e;
        }
    }

    public void complete(String id, int status, String body, String contentType) {
        repo.findById(id).ifPresent(r -> {
            r.setStatus(status);
            r.setResponseBody(body != null && body.length() <= MAX_BODY ? body : null);
            r.setContentType(contentType);
            repo.save(r);
        });
    }

    /** The request failed on our side (5xx or an exception): forget the key so the app may retry. */
    public void release(String id) {
        repo.deleteById(id);
    }

    @Transactional
    public void deleteOld() {
        repo.deleteOlderThan(System.currentTimeMillis() - 24 * 3_600_000L);
    }

    public static String sha256(String s) {
        return sha256(s.getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

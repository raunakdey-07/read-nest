package com.readnest.idempotency;

import jakarta.persistence.*;

/**
 * One "Idempotency-Key" the app sent with a money action (booking, wallet top-up, online payment).
 * If the same request comes again (double tap, retry after a network drop), the first answer is sent back
 * instead of doing it twice. Rows are deleted after 24 hours.
 */
@Entity
@Table(name = "idempotency_keys")
public class IdempotencyRecord implements org.springframework.data.domain.Persistable<String> {

    /** New rows are INSERTed (never merged over an existing key), so two servers can't both claim one key. */
    @Transient
    private boolean fresh = true;

    @Override
    public boolean isNew() { return fresh; }

    @PostLoad
    @PostPersist
    void markStored() { fresh = false; }

    @Id
    @Column(length = 64)
    private String id;                 // SHA-256 of user + key (the key itself is never stored)

    @Column(nullable = false, length = 64)
    private String requestHash;        // SHA-256 of method + path + body

    private int status;                // 0 = still running, else the HTTP status that was answered

    @Column(length = 20000)
    private String responseBody;

    @Column(length = 100)
    private String contentType;

    private long createdAt = System.currentTimeMillis();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String requestHash) { this.requestHash = requestHash; }
    public int getStatus() { return status; }
    public void setStatus(int status) { this.status = status; }
    public String getResponseBody() { return responseBody; }
    public void setResponseBody(String responseBody) { this.responseBody = responseBody; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getCreatedAt() { return createdAt; }
}

package com.readnest.auth;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Date;

/**
 * A pending email code. MongoDB "otp_codes". The TTL index makes MongoDB delete it by itself when it expires.
 * id = purpose + role + email, e.g. "LOGIN:CONSUMER:riya@gmail.com", so there is only one live code per person.
 */
@Document("otp_codes")
public class OtpCode {

    @Id
    private String id;
    private String hash;
    private String salt;
    private int attempts;
    private long sentAt;
    private int sentThisHour;
    private long hourStartedAt;

    @Indexed(expireAfterSeconds = 0)
    private Date expiresAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getHash() { return hash; }
    public void setHash(String hash) { this.hash = hash; }
    public String getSalt() { return salt; }
    public void setSalt(String salt) { this.salt = salt; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public long getSentAt() { return sentAt; }
    public void setSentAt(long sentAt) { this.sentAt = sentAt; }
    public int getSentThisHour() { return sentThisHour; }
    public void setSentThisHour(int sentThisHour) { this.sentThisHour = sentThisHour; }
    public long getHourStartedAt() { return hourStartedAt; }
    public void setHourStartedAt(long hourStartedAt) { this.hourStartedAt = hourStartedAt; }
    public Date getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Date expiresAt) { this.expiresAt = expiresAt; }
}

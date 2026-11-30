package com.readnest.consumer;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.List;

/**
 * A normal user (student / reader).
 * Stored in MongoDB, collection "consumers". Each consumer is one JSON-like document.
 */
@Document("consumers")
public class Consumer {

    @Id
    private String id;                 // MongoDB ObjectId as text

    private String name;

    @Indexed(unique = true)
    private String email;

    private String phone;
    private String passwordHash;
    private String city;
    private Double lat;
    private Double lng;
    private List<Long> favouriteLibraryIds = new ArrayList<>();   // ids of SQLite libraries
    private boolean active = true;
    private Boolean emailVerified;                                // true after an email code was confirmed
    private int walletBalance;                                    // rupees, changed only by WalletService
    private Integer dailyGoalMinutes;                             // study goal (null = 120)
    private long createdAt = System.currentTimeMillis();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }
    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
    public List<Long> getFavouriteLibraryIds() { return favouriteLibraryIds; }
    public void setFavouriteLibraryIds(List<Long> ids) { this.favouriteLibraryIds = ids; }
    public int getWalletBalance() { return walletBalance; }
    public void setWalletBalance(int walletBalance) { this.walletBalance = walletBalance; }
    public int getDailyGoalMinutes() { return dailyGoalMinutes == null ? 120 : dailyGoalMinutes; }
    public void setDailyGoalMinutes(Integer dailyGoalMinutes) { this.dailyGoalMinutes = dailyGoalMinutes; }
    public boolean isEmailVerified() { return Boolean.TRUE.equals(emailVerified); }
    public void setEmailVerified(Boolean emailVerified) { this.emailVerified = emailVerified; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}

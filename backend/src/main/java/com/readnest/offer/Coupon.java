package com.readnest.offer;

import jakarta.persistence.*;

/** A discount code created by a librarian for their library. Stored in SQLite, table "coupons". */
@Entity
@Table(name = "coupons", uniqueConstraints = @UniqueConstraint(columnNames = {"libraryId", "code"}))
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long libraryId;

    @Column(nullable = false)
    private String code;               // upper case, e.g. EXAM20

    private String title;              // e.g. "Exam season offer"
    private int percent;               // 1..90
    private int maxDiscount;           // rupees, 0 = no cap
    private int minAmount;             // rupees, 0 = no minimum
    private boolean active = true;
    private String validUntil;         // "2026-12-31" or null = no end date
    private int usedCount;
    private long createdAt = System.currentTimeMillis();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getLibraryId() { return libraryId; }
    public void setLibraryId(Long libraryId) { this.libraryId = libraryId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public int getPercent() { return percent; }
    public void setPercent(int percent) { this.percent = percent; }
    public int getMaxDiscount() { return maxDiscount; }
    public void setMaxDiscount(int maxDiscount) { this.maxDiscount = maxDiscount; }
    public int getMinAmount() { return minAmount; }
    public void setMinAmount(int minAmount) { this.minAmount = minAmount; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public String getValidUntil() { return validUntil; }
    public void setValidUntil(String validUntil) { this.validUntil = validUntil; }
    public int getUsedCount() { return usedCount; }
    public void setUsedCount(int usedCount) { this.usedCount = usedCount; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}

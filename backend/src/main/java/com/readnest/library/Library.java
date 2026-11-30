package com.readnest.library;

import jakarta.persistence.*;

/** A library / study space listed by a LIBRARIAN. Stored in SQLite, table "libraries". */
@Entity
@Table(name = "libraries")
public class Library {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long ownerId;              // StaffUser.id of the librarian

    @Column(nullable = false)
    private String name;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false)
    private String city;

    private double lat;
    private double lng;
    private int pricePerHour;
    private String openTime = "06:00";
    private String closeTime = "22:00";
    private boolean open24x7;
    private String amenities = "";     // comma separated, e.g. "wifi,ac,power"
    private String phone;
    @Column(length = 500)
    private String tourUrl;            // optional link: YouTube 360 / Google Street View / Matterport
    private Integer weekDiscount;      // % off for a 7-day pass (null = 10)
    private Integer monthDiscount;     // % off for a 30-day pass (null = 20)
    @Column(length = 2000)
    private String rules;              // house rules, one per line
    private Integer peakPercent;       // extra % for the busy slot (null = 0)
    private String peakSlot;           // which slot is "peak" (null = EVENING)
    private Integer weekendPercent;    // extra % on Saturday / Sunday (null = 0)
    private Integer commissionPercent; // admin override; null = platform default
    private Integer boost;             // admin ranking boost 0..3 (null = 0)
    private String checkinCode;        // secret on the desk QR poster (never sent to students)

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LibraryStatus status = LibraryStatus.PENDING;

    private String rejectReason;
    private long createdAt = System.currentTimeMillis();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public double getLat() { return lat; }
    public void setLat(double lat) { this.lat = lat; }
    public double getLng() { return lng; }
    public void setLng(double lng) { this.lng = lng; }
    public int getPricePerHour() { return pricePerHour; }
    public void setPricePerHour(int pricePerHour) { this.pricePerHour = pricePerHour; }
    public String getOpenTime() { return openTime; }
    public void setOpenTime(String openTime) { this.openTime = openTime; }
    public String getCloseTime() { return closeTime; }
    public void setCloseTime(String closeTime) { this.closeTime = closeTime; }
    public boolean isOpen24x7() { return open24x7; }
    public void setOpen24x7(boolean open24x7) { this.open24x7 = open24x7; }
    public String getAmenities() { return amenities; }
    public void setAmenities(String amenities) { this.amenities = amenities; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getTourUrl() { return tourUrl; }
    public void setTourUrl(String tourUrl) { this.tourUrl = tourUrl; }
    public int getWeekDiscount() { return weekDiscount == null ? 10 : weekDiscount; }
    public void setWeekDiscount(Integer weekDiscount) { this.weekDiscount = weekDiscount; }
    public int getMonthDiscount() { return monthDiscount == null ? 20 : monthDiscount; }
    public void setMonthDiscount(Integer monthDiscount) { this.monthDiscount = monthDiscount; }
    public String getRules() { return rules; }
    public void setRules(String rules) { this.rules = rules; }
    public int getPeakPercent() { return peakPercent == null ? 0 : peakPercent; }
    public void setPeakPercent(Integer peakPercent) { this.peakPercent = peakPercent; }
    public String getPeakSlot() { return peakSlot == null ? "EVENING" : peakSlot; }
    public void setPeakSlot(String peakSlot) { this.peakSlot = peakSlot; }
    public int getWeekendPercent() { return weekendPercent == null ? 0 : weekendPercent; }
    public void setWeekendPercent(Integer weekendPercent) { this.weekendPercent = weekendPercent; }
    public Integer getCommissionPercent() { return commissionPercent; }
    public void setCommissionPercent(Integer commissionPercent) { this.commissionPercent = commissionPercent; }
    public String getCheckinCode() { return checkinCode; }
    public void setCheckinCode(String checkinCode) { this.checkinCode = checkinCode; }
    public int getBoost() { return boost == null ? 0 : boost; }
    public void setBoost(Integer boost) { this.boost = boost; }
    public LibraryStatus getStatus() { return status; }
    public void setStatus(LibraryStatus status) { this.status = status; }
    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}

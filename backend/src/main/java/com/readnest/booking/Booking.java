package com.readnest.booking;

import jakarta.persistence.*;

/**
 * A seat booking. Stored in SQLite, table "bookings".
 *
 * This is the "bridge" between the two databases: the consumer lives in MongoDB,
 * so we keep their Mongo id as plain text (consumerId). There is no SQL foreign key
 * across databases - our Java code makes sure the ids are valid.
 */
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String code;               // shown as QR, e.g. RN7K2QX9

    @Column(nullable = false)
    private String consumerId;         // MongoDB Consumer.id
    private String consumerName;

    @Column(nullable = false)
    private Long libraryId;

    @Column(nullable = false)
    private Long seatId;
    private String seatLabel;

    @Column(nullable = false)
    private String date;               // first day, "2026-11-03" (stored as text: simple and sortable)
    private String endDate;            // last day (same as date for a 1-day booking)
    private Integer days;              // 1, 7 or 30

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Slot slot;

    private int amount;                // what the student pays, in rupees
    private Integer baseAmount;        // before discounts
    private Integer discount;          // plan discount + coupon
    private String couponCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status = BookingStatus.CONFIRMED;

    private String paymentMode;        // PAY_AT_LIBRARY, UPI_QR or ONLINE_TEST
    private Boolean paid;              // owner marks it paid after receiving money
    private Long paidAt;
    private long createdAt = System.currentTimeMillis();
    private Long checkedInAt;
    private Long cancelledAt;
    private Integer refundAmount;
    private Long refundedAt;           // when the refund was actually paid back
    private Integer commission;        // platform commission on this booking (rupees)
    private String razorpayOrderId;    // set when the student pays online
    private String razorpayPaymentId;
    private Integer checkInAttempts;   // wrong desk-QR codes typed (max 5)

    /** Optimistic locking: if two people change the same booking at once, the second save fails safely. */
    @Version
    private Long version;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getConsumerId() { return consumerId; }
    public void setConsumerId(String consumerId) { this.consumerId = consumerId; }
    public String getConsumerName() { return consumerName; }
    public void setConsumerName(String consumerName) { this.consumerName = consumerName; }
    public Long getLibraryId() { return libraryId; }
    public void setLibraryId(Long libraryId) { this.libraryId = libraryId; }
    public Long getSeatId() { return seatId; }
    public void setSeatId(Long seatId) { this.seatId = seatId; }
    public String getSeatLabel() { return seatLabel; }
    public void setSeatLabel(String seatLabel) { this.seatLabel = seatLabel; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getEndDate() { return endDate == null ? date : endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }
    public int getDays() { return days == null ? 1 : days; }
    public void setDays(Integer days) { this.days = days; }
    public int getBaseAmount() { return baseAmount == null ? amount : baseAmount; }
    public void setBaseAmount(Integer baseAmount) { this.baseAmount = baseAmount; }
    public int getDiscount() { return discount == null ? 0 : discount; }
    public void setDiscount(Integer discount) { this.discount = discount; }
    public String getCouponCode() { return couponCode; }
    public void setCouponCode(String couponCode) { this.couponCode = couponCode; }
    public Slot getSlot() { return slot; }
    public void setSlot(Slot slot) { this.slot = slot; }
    public int getAmount() { return amount; }
    public void setAmount(int amount) { this.amount = amount; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }
    public String getPaymentMode() { return paymentMode; }
    public void setPaymentMode(String paymentMode) { this.paymentMode = paymentMode; }
    public boolean isPaid() { return Boolean.TRUE.equals(paid); }
    public void setPaid(Boolean paid) { this.paid = paid; }
    public Long getPaidAt() { return paidAt; }
    public void setPaidAt(Long paidAt) { this.paidAt = paidAt; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
    public Long getCheckedInAt() { return checkedInAt; }
    public void setCheckedInAt(Long checkedInAt) { this.checkedInAt = checkedInAt; }
    public Long getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(Long cancelledAt) { this.cancelledAt = cancelledAt; }
    public Long getRefundedAt() { return refundedAt; }
    public void setRefundedAt(Long refundedAt) { this.refundedAt = refundedAt; }
    public int getCommission() { return commission == null ? 0 : commission; }
    public void setCommission(Integer commission) { this.commission = commission; }
    public String getRazorpayOrderId() { return razorpayOrderId; }
    public void setRazorpayOrderId(String razorpayOrderId) { this.razorpayOrderId = razorpayOrderId; }
    public String getRazorpayPaymentId() { return razorpayPaymentId; }
    public void setRazorpayPaymentId(String razorpayPaymentId) { this.razorpayPaymentId = razorpayPaymentId; }
    public int getCheckInAttempts() { return checkInAttempts == null ? 0 : checkInAttempts; }
    public void setCheckInAttempts(Integer checkInAttempts) { this.checkInAttempts = checkInAttempts; }
    public Long getVersion() { return version; }
    public Integer getRefundAmount() { return refundAmount; }
    public void setRefundAmount(Integer refundAmount) { this.refundAmount = refundAmount; }
}

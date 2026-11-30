package com.readnest.finance;

import jakarta.persistence.*;

/** Where ReadNest sends an owner's weekly payout. Stored in SQLite, table "owner_bank". Only the last 4 digits are kept. */
@Entity
@Table(name = "owner_bank")
public class OwnerBank {

    @Id
    private Long ownerId;
    private String holderName;
    private String bankName;
    private String ifsc;
    private String accountLast4;
    private long updatedAt = System.currentTimeMillis();

    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public String getHolderName() { return holderName; }
    public void setHolderName(String holderName) { this.holderName = holderName; }
    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }
    public String getIfsc() { return ifsc; }
    public void setIfsc(String ifsc) { this.ifsc = ifsc; }
    public String getAccountLast4() { return accountLast4; }
    public void setAccountLast4(String accountLast4) { this.accountLast4 = accountLast4; }
    public long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(long updatedAt) { this.updatedAt = updatedAt; }
}

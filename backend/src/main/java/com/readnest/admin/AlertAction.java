package com.readnest.admin;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/** An admin marked a fraud/risk alert as handled. MongoDB "alert_actions", id = the alert key. */
@Document("alert_actions")
public class AlertAction {

    @Id
    private String key;                // e.g. "CANCELS:665f…" or "UNPAID:3"
    private String note;
    private String adminName;
    private long at = System.currentTimeMillis();

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getAdminName() { return adminName; }
    public void setAdminName(String adminName) { this.adminName = adminName; }
    public long getAt() { return at; }
    public void setAt(long at) { this.at = at; }
}

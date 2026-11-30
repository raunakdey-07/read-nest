package com.readnest.study;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** One finished focus-timer session. Stored in MongoDB, collection "study_sessions". */
@Document("study_sessions")
public class StudySession {

    @Id
    private String id;
    @Indexed
    private String consumerId;
    private int minutes;
    private String label;              // e.g. "Physics", "UPSC prelims"
    private String date;               // local day "2026-11-03"
    private long createdAt = System.currentTimeMillis();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getConsumerId() { return consumerId; }
    public void setConsumerId(String consumerId) { this.consumerId = consumerId; }
    public int getMinutes() { return minutes; }
    public void setMinutes(int minutes) { this.minutes = minutes; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}

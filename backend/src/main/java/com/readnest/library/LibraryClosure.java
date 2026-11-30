package com.readnest.library;

import jakarta.persistence.*;

/** A day the library is closed (holiday, maintenance). No bookings can include it. SQLite "library_closures". */
@Entity
@Table(name = "library_closures", uniqueConstraints = @UniqueConstraint(columnNames = {"libraryId", "date"}))
public class LibraryClosure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long libraryId;

    @Column(nullable = false)
    private String date;               // "2026-11-12"
    private String reason;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getLibraryId() { return libraryId; }
    public void setLibraryId(Long libraryId) { this.libraryId = libraryId; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}

package com.readnest.library;

import jakarta.persistence.*;

/** One bookable seat inside a library, e.g. "B4". Stored in SQLite, table "seats". */
@Entity
@Table(name = "seats")
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long libraryId;

    @Column(nullable = false)
    private String label;              // "A1", "A2" ...

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SeatType type = SeatType.STANDARD;

    private double priceMultiplier = 1.0;   // cubicle could be 1.5 = 50% more
    private boolean active = true;          // owner can switch a seat off for repairs
    private String zone;                    // e.g. "Silent Hall", "Cubicles" (null = "Main hall")

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getLibraryId() { return libraryId; }
    public void setLibraryId(Long libraryId) { this.libraryId = libraryId; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public SeatType getType() { return type; }
    public void setType(SeatType type) { this.type = type; }
    public double getPriceMultiplier() { return priceMultiplier; }
    public void setPriceMultiplier(double priceMultiplier) { this.priceMultiplier = priceMultiplier; }
    public String getZone() { return zone == null || zone.isBlank() ? "Main hall" : zone; }
    public void setZone(String zone) { this.zone = zone; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}

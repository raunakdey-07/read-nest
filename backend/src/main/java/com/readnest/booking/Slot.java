package com.readnest.booking;

/** Fixed time slots a seat can be booked for. */
public enum Slot {
    MORNING("Morning", 6, 12),
    AFTERNOON("Afternoon", 12, 17),
    EVENING("Evening", 17, 22),
    FULL_DAY("Full day", 6, 22);

    private final String label;
    private final int startHour;
    private final int endHour;

    Slot(String label, int startHour, int endHour) {
        this.label = label;
        this.startHour = startHour;
        this.endHour = endHour;
    }

    public String getLabel() { return label; }
    public int getStartHour() { return startHour; }
    public int getEndHour() { return endHour; }
    public int hours() { return endHour - startHour; }

    /** Two slots clash if their hours overlap (FULL_DAY clashes with everything). */
    public boolean overlaps(Slot other) {
        return this.startHour < other.endHour && other.startHour < this.endHour;
    }
}

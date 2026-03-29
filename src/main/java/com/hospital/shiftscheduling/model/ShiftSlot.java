package com.hospital.shiftscheduling.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A concrete duty in time (for overlap checks and reports).
 */
public final class ShiftSlot {

    private String id;
    private ShiftType shiftType;
    private LocalDateTime start;
    private LocalDateTime end;
    /** For weekly backup: Monday of that week */
    private LocalDateTime weekAnchor;

    public ShiftSlot() {
    }

    public ShiftSlot(String id, ShiftType shiftType, LocalDateTime start, LocalDateTime end) {
        this.id = Objects.requireNonNull(id);
        this.shiftType = Objects.requireNonNull(shiftType);
        this.start = Objects.requireNonNull(start);
        this.end = Objects.requireNonNull(end);
    }

    public boolean overlaps(ShiftSlot other) {
        return start.isBefore(other.end) && end.isAfter(other.start);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public ShiftType getShiftType() {
        return shiftType;
    }

    public void setShiftType(ShiftType shiftType) {
        this.shiftType = shiftType;
    }

    public LocalDateTime getStart() {
        return start;
    }

    public void setStart(LocalDateTime start) {
        this.start = start;
    }

    public LocalDateTime getEnd() {
        return end;
    }

    public void setEnd(LocalDateTime end) {
        this.end = end;
    }

    public LocalDateTime getWeekAnchor() {
        return weekAnchor;
    }

    public void setWeekAnchor(LocalDateTime weekAnchor) {
        this.weekAnchor = weekAnchor;
    }
}

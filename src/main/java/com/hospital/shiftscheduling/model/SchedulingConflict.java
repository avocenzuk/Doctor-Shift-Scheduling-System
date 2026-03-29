package com.hospital.shiftscheduling.model;

/**
 * An uncovered slot or failed assignment attempt.
 */
public final class SchedulingConflict {

    private String shiftSlotId;
    private String message;

    public SchedulingConflict() {
    }

    public SchedulingConflict(String shiftSlotId, String message) {
        this.shiftSlotId = shiftSlotId;
        this.message = message;
    }

    public String getShiftSlotId() {
        return shiftSlotId;
    }

    public void setShiftSlotId(String shiftSlotId) {
        this.shiftSlotId = shiftSlotId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}

package com.hospital.shiftscheduling.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Persisted planning result: schedule, all slots in the period, and conflicts.
 */
public final class PlanningSnapshot {

    private Schedule schedule;
    private List<ShiftSlot> slots = new ArrayList<>();
    private List<SchedulingConflict> conflicts = new ArrayList<>();

    public PlanningSnapshot() {
    }

    public PlanningSnapshot(Schedule schedule, List<ShiftSlot> slots, List<SchedulingConflict> conflicts) {
        this.schedule = schedule;
        this.slots = slots != null ? new ArrayList<>(slots) : new ArrayList<>();
        this.conflicts = conflicts != null ? new ArrayList<>(conflicts) : new ArrayList<>();
    }

    public Schedule getSchedule() {
        return schedule;
    }

    public void setSchedule(Schedule schedule) {
        this.schedule = schedule;
    }

    public List<ShiftSlot> getSlots() {
        return slots;
    }

    public void setSlots(List<ShiftSlot> slots) {
        this.slots = slots != null ? slots : new ArrayList<>();
    }

    public List<SchedulingConflict> getConflicts() {
        return conflicts;
    }

    public void setConflicts(List<SchedulingConflict> conflicts) {
        this.conflicts = conflicts != null ? conflicts : new ArrayList<>();
    }
}

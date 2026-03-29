package com.hospital.shiftscheduling.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Planning result: period and all assignments.
 */
public final class Schedule {

    private LocalDate periodStart;
    private LocalDate periodEnd;
    private List<Assignment> assignments = new ArrayList<>();

    public Schedule() {
    }

    public Schedule(LocalDate periodStart, LocalDate periodEnd, List<Assignment> assignments) {
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
        this.assignments = assignments != null ? new ArrayList<>(assignments) : new ArrayList<>();
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(LocalDate periodStart) {
        this.periodStart = periodStart;
    }

    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(LocalDate periodEnd) {
        this.periodEnd = periodEnd;
    }

    public List<Assignment> getAssignments() {
        return assignments;
    }

    public void setAssignments(List<Assignment> assignments) {
        this.assignments = assignments != null ? assignments : new ArrayList<>();
    }
}

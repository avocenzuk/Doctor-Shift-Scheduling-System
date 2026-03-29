package com.hospital.shiftscheduling.model;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class Absence {

    private String id;
    private String doctorId;
    private LocalDate startDate;
    private LocalDate endDate;
    private AbsenceType type;

    public Absence() {
    }

    public Absence(String id, String doctorId, LocalDate startDate, LocalDate endDate, AbsenceType type) {
        this.id = Objects.requireNonNull(id);
        this.doctorId = Objects.requireNonNull(doctorId);
        this.startDate = Objects.requireNonNull(startDate);
        this.endDate = endDate;
        this.type = Objects.requireNonNull(type);
    }

    /**
     * Bei mehreren überlappenden Einträgen: frühestes {@link #getStartDate()}, dann {@link #getId()}
     * für stabile Anzeige in der Kalenderzelle.
     */
    public static Optional<Absence> firstOverlapping(String doctorId, LocalDate day, List<Absence> all) {
        return all.stream()
                .filter(a -> doctorId.equals(a.getDoctorId()) && a.overlaps(day))
                .min(Comparator.comparing(Absence::getStartDate).thenComparing(Absence::getId));
    }

    /** When {@code endDate} is {@code null}, the interval is open-ended (e.g. employment ended). */
    public boolean overlaps(LocalDate day) {
        if (day.isBefore(startDate)) {
            return false;
        }
        return endDate == null || !day.isAfter(endDate);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(String doctorId) {
        this.doctorId = doctorId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public AbsenceType getType() {
        return type;
    }

    public void setType(AbsenceType type) {
        this.type = type;
    }
}

package com.hospital.shiftscheduling.model;

/**
 * A detected rule violation in a built schedule (for reporting).
 */
public final class Violation {

    private String doctorId;
    private String description;

    public Violation() {
    }

    public Violation(String doctorId, String description) {
        this.doctorId = doctorId;
        this.description = description;
    }

    public String getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(String doctorId) {
        this.doctorId = doctorId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}

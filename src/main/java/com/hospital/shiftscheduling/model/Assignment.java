package com.hospital.shiftscheduling.model;

import java.util.Objects;

public final class Assignment {

    private String doctorId;
    private String shiftSlotId;

    public Assignment() {
    }

    public Assignment(String doctorId, String shiftSlotId) {
        this.doctorId = Objects.requireNonNull(doctorId);
        this.shiftSlotId = Objects.requireNonNull(shiftSlotId);
    }

    public String getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(String doctorId) {
        this.doctorId = doctorId;
    }

    public String getShiftSlotId() {
        return shiftSlotId;
    }

    public void setShiftSlotId(String shiftSlotId) {
        this.shiftSlotId = shiftSlotId;
    }
}

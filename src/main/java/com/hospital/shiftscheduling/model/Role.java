package com.hospital.shiftscheduling.model;

/**
 * Professional role (e.g. Oberarzt, Assistenzarzt, lead physician, chief physician).
 */
public enum Role {
    CHIEF_PHYSICIAN,
    LEAD_PHYSICIAN,
    SENIOR_DOCTOR,
    /** Oberarzt mit Nachtdienst (nur diese Personen planen Nacht primär) */
    NIGHT_DOCTOR,
    RESIDENT_DOCTOR
}

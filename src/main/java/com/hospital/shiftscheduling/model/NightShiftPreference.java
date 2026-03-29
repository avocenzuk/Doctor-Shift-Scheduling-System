package com.hospital.shiftscheduling.model;

/**
 * Bevorzugte Nachtdienst-Tage für {@link Role#NIGHT_DOCTOR} (PEP-Planung).
 */
public enum NightShiftPreference {
    /** Keine Zuordnung — neutral */
    NONE,
    /** Freitag–Sonntag (Nachtbeginn Fr/Sa/So) */
    WEEKEND_FRI_SUN,
    /** Montag–Donnerstag */
    WEEKDAY_MON_THU
}

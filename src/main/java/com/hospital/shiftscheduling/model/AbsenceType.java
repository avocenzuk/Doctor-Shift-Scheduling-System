package com.hospital.shiftscheduling.model;

/**
 * Abwesenheitsarten; {@link #shortLabel()} = Kürzel in der Kalenderzelle.
 */
public enum AbsenceType {
    VACATION,
    SICK_LEAVE,
    TRAINING,
    MATERNITY_LEAVE,
    OVERTIME_COMPENSATION,
    /** Austritt: kein Enddatum — Abwesenheit ab Startdatum ohne Ende. */
    RESIGNATION,
    OTHER;

    /** Kurzzeichen im Dienstplan (Kalenderzelle). */
    public String shortLabel() {
        return switch (this) {
            case VACATION -> "F";
            case SICK_LEAVE -> "K";
            case TRAINING -> "Fo";
            case MATERNITY_LEAVE -> "Mu";
            case OVERTIME_COMPENSATION -> "Ko";
            case RESIGNATION -> "Aus";
            case OTHER -> "…";
        };
    }

    /** Anzeige in Listen / ComboBox (Legende). */
    public String description() {
        return switch (this) {
            case VACATION -> "Ferien";
            case SICK_LEAVE -> "Krank";
            case TRAINING -> "Fortbildung";
            case MATERNITY_LEAVE -> "Mutterschaftspause";
            case OVERTIME_COMPENSATION -> "Kompensation Überstunden";
            case RESIGNATION -> "Austritt / Kündigung";
            case OTHER -> "Sonstiges";
        };
    }
}

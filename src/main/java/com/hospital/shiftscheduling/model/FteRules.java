package com.hospital.shiftscheduling.model;

import java.time.DayOfWeek;

/**
 * Vollzeit = 1,0 FTE; Referenz 46 h/Woche. Teilzeit: Werktage (Mo–Fr) proportional zur Stelle.
 */
public final class FteRules {

    private static final double FULL_TIME_EPS = 1e-6;

    private FteRules() {
    }

    public static boolean isFullTime(double fte) {
        return fte >= 1.0 - FULL_TIME_EPS;
    }

    /**
     * Anzahl der zu wählenden Werktage (Mo–Fr) für Teilzeit, z. B. 0,8 → 4.
     */
    public static int expectedWeekdaySelections(double fte) {
        if (isFullTime(fte)) {
            return 5;
        }
        int n = (int) Math.round(5.0 * fte);
        return Math.max(1, Math.min(5, n));
    }

    /** Standard Mo–Fr, wenn in den Daten keine Präferenz steht (Migration). */
    public static void fillDefaultWeekdaysIfEmpty(Doctor doctor) {
        if (doctor == null || isFullTime(doctor.getFte())) {
            return;
        }
        if (!doctor.getPreferredWeekdays().isEmpty()) {
            return;
        }
        int n = expectedWeekdaySelections(doctor.getFte());
        for (int i = 0; i < n; i++) {
            doctor.getPreferredWeekdays().add(DayOfWeek.of(i + 1).name());
        }
        if (doctor.getRole() == Role.NIGHT_DOCTOR
                && doctor.getNightShiftPreference() == NightShiftPreference.WEEKEND_FRI_SUN) {
            doctor.getPreferredWeekdays().add(DayOfWeek.FRIDAY.name());
            doctor.getPreferredWeekdays().add(DayOfWeek.SATURDAY.name());
            doctor.getPreferredWeekdays().add(DayOfWeek.SUNDAY.name());
        }
    }
}

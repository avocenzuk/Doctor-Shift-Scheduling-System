package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftType;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * Default eligible shift types and trust-time flag when creating a doctor from role.
 */
public final class DoctorDefaults {

    private DoctorDefaults() {
    }

    public static Set<ShiftType> eligibleShiftsForRole(Role role) {
        return switch (role) {
            // Mo–Fr: 1 (Früh), 3 (Spät), 2 (Station 08–17, mehrere Slots); WE „WE“ 07–19; Nacht
            case RESIDENT_DOCTOR -> EnumSet.of(
                    ShiftType.DAY_DUTY_07_16,
                    ShiftType.LATE_DUTY_10_30_19,
                    ShiftType.RESIDENT_DEPARTMENT_08_17,
                    ShiftType.RESIDENT_WEEKEND_07_19,
                    ShiftType.NIGHT_DUTY_19_07,
                    ShiftType.NIGHT_DUTY_WEEKEND_19_07);
            // Oberarzt: Tag „1“ (08–17), H1/H2 wie Chefarzt — sonst nichts
            case SENIOR_DOCTOR -> EnumSet.of(
                    ShiftType.SENIOR_DAY_08_17,
                    ShiftType.HINTERGRUND_WEEKDAY,
                    ShiftType.HINTERGRUND_WEEKEND);
            // Nur Nacht (PEP „8“ / „8W“), keine Tage/Spät/Pikett
            case NIGHT_DOCTOR -> EnumSet.of(
                    ShiftType.NIGHT_DUTY_19_07,
                    ShiftType.NIGHT_DUTY_WEEKEND_19_07);
            case LEAD_PHYSICIAN, CHIEF_PHYSICIAN -> EnumSet.of(
                    ShiftType.CHIEF_LEAD_DAY_08_17,
                    ShiftType.HINTERGRUND_WEEKDAY,
                    ShiftType.HINTERGRUND_WEEKEND);
        };
    }

    /**
     * Ensures doctors saved before weekend types existed get matching weekend eligibility.
     */
    public static void migrateWeekendEligibility(com.hospital.shiftscheduling.model.Doctor d) {
        var s = d.getEligibleShiftTypes();
        if (s.contains(ShiftType.DAY_DUTY_07_16)) {
            s.add(ShiftType.DAY_DUTY_WEEKEND_07_16);
        }
        if (s.contains(ShiftType.LATE_DUTY_10_30_19)
                && d.getRole() != Role.RESIDENT_DOCTOR) {
            s.add(ShiftType.LATE_DUTY_WEEKEND_10_30_19);
        }
        if (s.contains(ShiftType.NIGHT_DUTY_19_07)) {
            s.add(ShiftType.NIGHT_DUTY_WEEKEND_19_07);
        }
    }

    /**
     * Ergänzt fehlende erlaubte Schichttypen gemäß Rolle (FTE steuert die Planung hier nicht —
     * ohne passende Typen bleiben Kalendertage leer).
     */
    public static void mergeRoleDefaultEligibility(Doctor d) {
        Set<ShiftType> defaults = eligibleShiftsForRole(d.getRole());
        if (d.getEligibleShiftTypes() == null) {
            d.setEligibleShiftTypes(new HashSet<>(defaults));
            return;
        }
        d.getEligibleShiftTypes().addAll(defaults);
    }

    /**
     * Nacht nur für {@link Role#NIGHT_DOCTOR} und Assistenzärzte — alte JSON-Einträge für Oberärzte
     * ohne Nachtrolle bereinigen.
     */
    /** Entfernt P1 aus der Freigabe für Nacht-Oberärzte (Regel: nie Pikett). */
    public static void sanitizeBackupForNightDoctor(Doctor d) {
        if (d.getRole() != Role.NIGHT_DOCTOR || d.getEligibleShiftTypes() == null) {
            return;
        }
        d.getEligibleShiftTypes().remove(ShiftType.BACKUP_ON_CALL_WEEK);
    }

    /** Nachtärzte: nur Werktags-/WE-Nacht (8/8W) in der Freigabe. */
    public static void sanitizeNightDoctorOnlyNightShifts(Doctor d) {
        if (d.getRole() != Role.NIGHT_DOCTOR || d.getEligibleShiftTypes() == null) {
            return;
        }
        d.getEligibleShiftTypes().removeIf(t ->
                t != ShiftType.NIGHT_DUTY_19_07 && t != ShiftType.NIGHT_DUTY_WEEKEND_19_07);
    }

    /** Spätdienst (3) nur Assistenzärzte; WE kein Spät für Assistenzärzte. */
    public static void sanitizeSpaetOnlyResidents(Doctor d) {
        if (d.getEligibleShiftTypes() == null) {
            return;
        }
        if (d.getRole() != Role.RESIDENT_DOCTOR) {
            d.getEligibleShiftTypes().remove(ShiftType.LATE_DUTY_10_30_19);
            d.getEligibleShiftTypes().remove(ShiftType.LATE_DUTY_WEEKEND_10_30_19);
        } else {
            d.getEligibleShiftTypes().remove(ShiftType.LATE_DUTY_WEEKEND_10_30_19);
        }
    }

    public static void sanitizeNightEligibilityForRole(Doctor d) {
        Role r = d.getRole();
        if (r == Role.NIGHT_DOCTOR || r == Role.RESIDENT_DOCTOR) {
            return;
        }
        Set<ShiftType> s = d.getEligibleShiftTypes();
        if (s == null) {
            return;
        }
        s.remove(ShiftType.NIGHT_DUTY_19_07);
        s.remove(ShiftType.NIGHT_DUTY_WEEKEND_19_07);
    }

    /**
     * Chefarzt / Leitender: nur „9“ (08–17), H1 (Woche), H2 (WE) — kein klassisches Pikett-Woche.
     */
    public static void sanitizeChiefLeadShiftTypes(Doctor d) {
        if (d.getRole() != Role.CHIEF_PHYSICIAN && d.getRole() != Role.LEAD_PHYSICIAN) {
            return;
        }
        Set<ShiftType> s = d.getEligibleShiftTypes();
        if (s == null) {
            d.setEligibleShiftTypes(new HashSet<>(eligibleShiftsForRole(d.getRole())));
            return;
        }
        s.remove(ShiftType.BACKUP_ON_CALL_WEEK);
        s.add(ShiftType.CHIEF_LEAD_DAY_08_17);
        s.add(ShiftType.HINTERGRUND_WEEKDAY);
        s.add(ShiftType.HINTERGRUND_WEEKEND);
    }

    /**
     * Oberarzt: nur Stations-„1“ (08–17) und H1/H2 — kein altes 07–16/WE-Tag/Pikett/Spät.
     */
    public static void sanitizeSeniorDoctorShiftTypes(Doctor d) {
        if (d.getRole() != Role.SENIOR_DOCTOR) {
            return;
        }
        Set<ShiftType> s = d.getEligibleShiftTypes();
        if (s == null) {
            d.setEligibleShiftTypes(new HashSet<>(eligibleShiftsForRole(Role.SENIOR_DOCTOR)));
            d.setTrustBasedWorkingTime(true);
            return;
        }
        s.remove(ShiftType.DAY_DUTY_07_16);
        s.remove(ShiftType.DAY_DUTY_WEEKEND_07_16);
        s.remove(ShiftType.BACKUP_ON_CALL_WEEK);
        s.remove(ShiftType.LATE_DUTY_10_30_19);
        s.remove(ShiftType.LATE_DUTY_WEEKEND_10_30_19);
        s.remove(ShiftType.NIGHT_DUTY_19_07);
        s.remove(ShiftType.NIGHT_DUTY_WEEKEND_19_07);
        s.add(ShiftType.SENIOR_DAY_08_17);
        s.add(ShiftType.HINTERGRUND_WEEKDAY);
        s.add(ShiftType.HINTERGRUND_WEEKEND);
        /* Wie Chefarzt/Leitende: volle H1/H2-Woche mit „1“ übersteigt sonst das Wochenstundenlimit. */
        d.setTrustBasedWorkingTime(true);
    }

    /**
     * Assistenzarzt: „2“ (Station), „WE“ (07–19) statt altem WE-Tag; Früh „1“ und Spät „3“ bleiben.
     */
    public static void sanitizeResidentShiftTypes(Doctor d) {
        if (d.getRole() != Role.RESIDENT_DOCTOR) {
            return;
        }
        Set<ShiftType> s = d.getEligibleShiftTypes();
        if (s == null) {
            d.setEligibleShiftTypes(new HashSet<>(eligibleShiftsForRole(Role.RESIDENT_DOCTOR)));
            return;
        }
        s.remove(ShiftType.DAY_DUTY_WEEKEND_07_16);
        s.add(ShiftType.RESIDENT_DEPARTMENT_08_17);
        s.add(ShiftType.RESIDENT_WEEKEND_07_19);
    }

    /** Vertrauenszeit: Leitung/Chef/Oberarzt (Hintergrund-Blöcke mit Tagdienst). */
    public static boolean trustBasedForRole(Role role) {
        return role == Role.LEAD_PHYSICIAN || role == Role.CHIEF_PHYSICIAN || role == Role.SENIOR_DOCTOR;
    }
}

package com.hospital.shiftscheduling.validation;

import com.hospital.shiftscheduling.model.Absence;
import com.hospital.shiftscheduling.model.AbsenceType;
import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.PlanningSettings;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConstraintCheckerTest {

    @Test
    void absenceOnFridayOrSundayDoesNotBlockSaturdayWe() {
        Doctor d = new Doctor("1", "T", "U", Role.RESIDENT_DOCTOR, 1.0);
        ShiftSlot satWe = new ShiftSlot("rwe-sat", ShiftType.RESIDENT_WEEKEND_07_19,
                LocalDateTime.of(2026, 3, 14, 7, 0),
                LocalDateTime.of(2026, 3, 14, 19, 0));
        Absence fri = new Absence("a1", "1",
                LocalDate.of(2026, 3, 13), LocalDate.of(2026, 3, 13), AbsenceType.VACATION);
        Absence sun = new Absence("a2", "1",
                LocalDate.of(2026, 3, 15), LocalDate.of(2026, 3, 15), AbsenceType.VACATION);
        assertFalse(ConstraintChecker.isAbsentOnSlot(d, satWe, List.of(fri)));
        assertFalse(ConstraintChecker.isAbsentOnSlot(d, satWe, List.of(sun)));
        Absence satOff = new Absence("a3", "1",
                LocalDate.of(2026, 3, 14), LocalDate.of(2026, 3, 14), AbsenceType.VACATION);
        assertTrue(ConstraintChecker.isAbsentOnSlot(d, satWe, List.of(satOff)));
    }

    /** Ein Intervall Fr–So (alle drei Tage) enthält Sa → WE an diesem Sa blockiert. */
    @Test
    void absenceFridayThroughSundayBlocksSaturdayWe() {
        Doctor d = new Doctor("1", "T", "U", Role.RESIDENT_DOCTOR, 1.0);
        ShiftSlot satWe = new ShiftSlot("rwe-sat", ShiftType.RESIDENT_WEEKEND_07_19,
                LocalDateTime.of(2026, 3, 14, 7, 0),
                LocalDateTime.of(2026, 3, 14, 19, 0));
        Absence friThroughSun = new Absence("a4", "1",
                LocalDate.of(2026, 3, 13), LocalDate.of(2026, 3, 15), AbsenceType.VACATION);
        assertTrue(ConstraintChecker.isAbsentOnSlot(d, satWe, List.of(friThroughSun)));
    }

    @Test
    void resignationOpenEndedAbsentFromStartOnwards() {
        Absence quit = new Absence("q", "1", LocalDate.of(2026, 3, 31), null, AbsenceType.RESIGNATION);
        assertFalse(quit.overlaps(LocalDate.of(2026, 3, 30)));
        assertTrue(quit.overlaps(LocalDate.of(2026, 3, 31)));
        assertTrue(quit.overlaps(LocalDate.of(2030, 1, 1)));
    }

    @Test
    void rejectsAssignmentWhenAbsent() {
        Doctor d = new Doctor("1", "Test", "User", Role.RESIDENT_DOCTOR, 1.0);
        d.getEligibleShiftTypes().addAll(EnumSet.of(ShiftType.DAY_DUTY_07_16));
        ShiftSlot slot = new ShiftSlot("s1", ShiftType.DAY_DUTY_07_16,
                LocalDateTime.of(2026, 3, 10, 7, 0),
                LocalDateTime.of(2026, 3, 10, 16, 0));
        List<Absence> absences = List.of(new Absence("a1", "1",
                LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 12), AbsenceType.VACATION));
        PlanningSettings settings = new PlanningSettings();
        String msg = ConstraintChecker.validateAssignment(d, slot, List.of(), Map.of("s1", slot),
                absences, settings);
        assertNotNull(msg);
    }

    @Test
    void allowsSimpleAssignment() {
        Doctor d = new Doctor("1", "Test", "User", Role.RESIDENT_DOCTOR, 1.0);
        d.getEligibleShiftTypes().addAll(EnumSet.of(ShiftType.DAY_DUTY_07_16));
        ShiftSlot slot = new ShiftSlot("s1", ShiftType.DAY_DUTY_07_16,
                LocalDateTime.of(2026, 3, 10, 7, 0),
                LocalDateTime.of(2026, 3, 10, 16, 0));
        PlanningSettings settings = new PlanningSettings();
        String msg = ConstraintChecker.validateAssignment(d, slot, List.of(), Map.of("s1", slot),
                List.of(), settings);
        assertNull(msg);
    }

    @Test
    void detectsOverlap() {
        Doctor d = new Doctor("1", "Test", "User", Role.RESIDENT_DOCTOR, 1.0);
        d.getEligibleShiftTypes().addAll(EnumSet.of(ShiftType.DAY_DUTY_07_16, ShiftType.LATE_DUTY_10_30_19));
        ShiftSlot day = new ShiftSlot("day", ShiftType.DAY_DUTY_07_16,
                LocalDateTime.of(2026, 3, 10, 7, 0),
                LocalDateTime.of(2026, 3, 10, 16, 0));
        ShiftSlot late = new ShiftSlot("late", ShiftType.LATE_DUTY_10_30_19,
                LocalDateTime.of(2026, 3, 10, 10, 30),
                LocalDateTime.of(2026, 3, 10, 19, 0));
        Map<String, ShiftSlot> map = new HashMap<>();
        map.put("day", day);
        map.put("late", late);
        List<Assignment> tent = List.of(new Assignment("1", "day"));
        PlanningSettings settings = new PlanningSettings();
        String msg = ConstraintChecker.validateAssignment(d, late, tent, map, List.of(), settings);
        assertNotNull(msg);
    }

    @Test
    void allowsChiefNineThenH1SameEveningDespiteShortRestGap() {
        Doctor d = new Doctor("c1", "Test", "Chief", Role.CHIEF_PHYSICIAN, 1.0);
        d.setTrustBasedWorkingTime(true);
        d.getEligibleShiftTypes().addAll(EnumSet.of(
                ShiftType.CHIEF_LEAD_DAY_08_17, ShiftType.HINTERGRUND_WEEKDAY));
        ShiftSlot nine = new ShiftSlot("s9", ShiftType.CHIEF_LEAD_DAY_08_17,
                LocalDateTime.of(2026, 3, 9, 8, 0),
                LocalDateTime.of(2026, 3, 9, 17, 0));
        ShiftSlot h1 = new ShiftSlot("h1", ShiftType.HINTERGRUND_WEEKDAY,
                LocalDateTime.of(2026, 3, 9, 18, 0),
                LocalDateTime.of(2026, 3, 10, 8, 0));
        Map<String, ShiftSlot> map = new HashMap<>();
        map.put("s9", nine);
        PlanningSettings settings = new PlanningSettings();
        String msg = ConstraintChecker.validateAssignment(d, h1, List.of(new Assignment("c1", "s9")), map,
                List.of(), settings);
        assertNull(msg);
    }

    @Test
    void prohibitConsecutiveHintergrundWeeksAppliesToH1Weekday() {
        PlanningSettings settings = new PlanningSettings();
        settings.setProhibitConsecutiveBackupWeeks(true);
        Doctor d = new Doctor("c1", "Test", "Chief", Role.CHIEF_PHYSICIAN, 1.0);
        d.setTrustBasedWorkingTime(true);
        d.getEligibleShiftTypes().addAll(EnumSet.of(
                ShiftType.CHIEF_LEAD_DAY_08_17,
                ShiftType.HINTERGRUND_WEEKDAY,
                ShiftType.HINTERGRUND_WEEKEND));
        ShiftSlot h1Week1 = new ShiftSlot("h1w1", ShiftType.HINTERGRUND_WEEKDAY,
                LocalDateTime.of(2026, 3, 9, 18, 0),
                LocalDateTime.of(2026, 3, 10, 8, 0));
        ShiftSlot h1Week2 = new ShiftSlot("h1w2", ShiftType.HINTERGRUND_WEEKDAY,
                LocalDateTime.of(2026, 3, 16, 18, 0),
                LocalDateTime.of(2026, 3, 17, 8, 0));
        Map<String, ShiftSlot> map = Map.of("h1w1", h1Week1, "h1w2", h1Week2);
        List<Assignment> tent = List.of(new Assignment("c1", "h1w1"));
        String msg = ConstraintChecker.validateAssignment(d, h1Week2, tent, map, List.of(), settings);
        assertNotNull(msg);
    }

    @Test
    void relaxHintergrundMandatoryBlockStillBlocksConsecutiveH1Weeks() {
        PlanningSettings settings = new PlanningSettings();
        settings.setProhibitConsecutiveBackupWeeks(true);
        Doctor d = new Doctor("c1", "Test", "Chief", Role.CHIEF_PHYSICIAN, 1.0);
        d.setTrustBasedWorkingTime(true);
        d.getEligibleShiftTypes().addAll(EnumSet.of(
                ShiftType.CHIEF_LEAD_DAY_08_17,
                ShiftType.HINTERGRUND_WEEKDAY,
                ShiftType.HINTERGRUND_WEEKEND));
        ShiftSlot h1Week1 = new ShiftSlot("h1w1", ShiftType.HINTERGRUND_WEEKDAY,
                LocalDateTime.of(2026, 3, 9, 18, 0),
                LocalDateTime.of(2026, 3, 10, 8, 0));
        ShiftSlot h1Week2 = new ShiftSlot("h1w2", ShiftType.HINTERGRUND_WEEKDAY,
                LocalDateTime.of(2026, 3, 16, 18, 0),
                LocalDateTime.of(2026, 3, 17, 8, 0));
        Map<String, ShiftSlot> map = Map.of("h1w1", h1Week1, "h1w2", h1Week2);
        List<Assignment> tent = List.of(new Assignment("c1", "h1w1"));
        assertNotNull(ConstraintChecker.validateAssignment(d, h1Week2, tent, map, List.of(), settings));
        assertNotNull(ConstraintChecker.validateAssignment(d, h1Week2, tent, map, List.of(), settings, false, true,
                false, false));
    }

    @Test
    void partTimeWeekendWeAndEightWNotBlockedByMoFrPrefs() {
        PlanningSettings settings = new PlanningSettings();
        Doctor resident = new Doctor("r1", "A", "B", Role.RESIDENT_DOCTOR, 0.8);
        resident.getEligibleShiftTypes().add(ShiftType.RESIDENT_WEEKEND_07_19);
        for (String dow : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY")) {
            resident.getPreferredWeekdays().add(dow);
        }
        ShiftSlot satWe = new ShiftSlot("rwe-sat", ShiftType.RESIDENT_WEEKEND_07_19,
                LocalDateTime.of(2026, 3, 7, 7, 0),
                LocalDateTime.of(2026, 3, 7, 19, 0));
        Map<String, ShiftSlot> mapR = Map.of("rwe-sat", satWe);
        assertNull(ConstraintChecker.validateAssignment(resident, satWe, List.of(), mapR, List.of(), settings));

        Doctor night = new Doctor("n1", "N", "D", Role.NIGHT_DOCTOR, 0.8);
        night.getEligibleShiftTypes().add(ShiftType.NIGHT_DUTY_WEEKEND_19_07);
        for (String dow : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY")) {
            night.getPreferredWeekdays().add(dow);
        }
        ShiftSlot sun8w = new ShiftSlot("n-sun-we", ShiftType.NIGHT_DUTY_WEEKEND_19_07,
                LocalDateTime.of(2026, 3, 8, 19, 0),
                LocalDateTime.of(2026, 3, 9, 7, 0));
        Map<String, ShiftSlot> mapN = Map.of("n-sun-we", sun8w);
        assertNull(ConstraintChecker.validateAssignment(night, sun8w, List.of(), mapN, List.of(), settings));
    }

    @Test
    void partTimeHintergrundH1H2NotBlockedByMoFrPrefs() {
        PlanningSettings settings = new PlanningSettings();
        Doctor d = new Doctor("h1", "H", "Two", Role.RESIDENT_DOCTOR, 0.8);
        d.getEligibleShiftTypes().addAll(EnumSet.of(
                ShiftType.HINTERGRUND_WEEKDAY, ShiftType.HINTERGRUND_WEEKEND));
        for (String dow : List.of("TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY")) {
            d.getPreferredWeekdays().add(dow);
        }
        ShiftSlot h1Mon = new ShiftSlot("h1-mon", ShiftType.HINTERGRUND_WEEKDAY,
                LocalDateTime.of(2026, 3, 9, 18, 0),
                LocalDateTime.of(2026, 3, 10, 8, 0));
        assertNull(ConstraintChecker.validateAssignment(d, h1Mon, List.of(), Map.of("h1-mon", h1Mon), List.of(), settings));

        ShiftSlot h2 = new ShiftSlot("h2-sat", ShiftType.HINTERGRUND_WEEKEND,
                LocalDateTime.of(2026, 3, 7, 8, 0),
                LocalDateTime.of(2026, 3, 8, 20, 0));
        assertNull(ConstraintChecker.validateAssignment(d, h2, List.of(), Map.of("h2-sat", h2), List.of(), settings));
    }
}

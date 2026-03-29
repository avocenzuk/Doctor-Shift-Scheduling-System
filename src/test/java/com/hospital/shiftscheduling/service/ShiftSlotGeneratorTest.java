package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.PlanningSettings;
import com.hospital.shiftscheduling.model.ShiftType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShiftSlotGeneratorTest {

    @Test
    void generatesDailyAndWeeklySlots() {
        PlanningSettings s = new PlanningSettings();
        LocalDate start = LocalDate.of(2026, 3, 9);
        LocalDate end = LocalDate.of(2026, 3, 15);
        var slots = ShiftSlotGenerator.generateSlots(start, end, s);
        // 5×(Tag+Spät+N×„2“+Nacht+9+Ober-1+H1) + 2×(WE+Nacht) + Pikett + H2; N=8
        assertTrue(slots.size() >= 5 * (3 + 8 + 3) + 4 + 1 + 1);
        assertTrue(slots.stream().anyMatch(x -> x.getShiftType().name().contains("BACKUP")));
    }

    @Test
    void publicHolidayWeekday_likeWeekend_onlyWe8wH2_noNineOneAssist123H1() {
        PlanningSettings ps = new PlanningSettings();
        ps.setUseAppenzellAusserrhodenHolidayCalendar(false);
        ps.getPublicHolidayDates().add("2026-06-10");
        LocalDate d = LocalDate.of(2026, 6, 10);
        var slots = ShiftSlotGenerator.generateSlots(d, d, ps, 2, 2);
        assertTrue(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19
                && s.getStart().toLocalDate().equals(d)));
        assertTrue(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.NIGHT_DUTY_WEEKEND_19_07
                && s.getStart().toLocalDate().equals(d)));
        assertTrue(slots.stream().anyMatch(s -> s.getId().startsWith("h2-ph-")));
        assertFalse(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.CHIEF_LEAD_DAY_08_17));
        assertFalse(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.SENIOR_DAY_08_17));
        assertFalse(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.DAY_DUTY_07_16));
        assertFalse(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.LATE_DUTY_10_30_19));
        assertFalse(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.RESIDENT_DEPARTMENT_08_17));
        assertFalse(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY));
        assertFalse(slots.stream().anyMatch(s -> s.getShiftType() == ShiftType.NIGHT_DUTY_19_07));
    }
}

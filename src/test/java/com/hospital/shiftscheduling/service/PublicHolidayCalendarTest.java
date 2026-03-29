package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.PlanningSettings;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicHolidayCalendarTest {

    @Test
    void easter2026Western() {
        assertEquals(LocalDate.of(2026, 4, 5), PublicHolidayCalendar.easterSundayWestern(2026));
    }

    @Test
    void appenzellAusserrhodenIncludesFixedAndEasterBased2026() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        Set<LocalDate> h = PublicHolidayCalendar.appenzellAusserrhoden(from, to);
        assertTrue(h.contains(LocalDate.of(2026, 1, 1)));
        assertTrue(h.contains(LocalDate.of(2026, 5, 1)));
        assertTrue(h.contains(LocalDate.of(2026, 8, 1)));
        assertTrue(h.contains(LocalDate.of(2026, 12, 25)));
        /* Karfreitag 2026 = 3. Apr., Ostermontag = 6. Apr. */
        assertTrue(h.contains(LocalDate.of(2026, 4, 3)));
        assertTrue(h.contains(LocalDate.of(2026, 4, 6)));
    }

    @Test
    void effectiveMergesManualAndDisablesAr() {
        PlanningSettings ps = new PlanningSettings();
        ps.getPublicHolidayDates().add("2026-06-10");
        ps.setUseAppenzellAusserrhodenHolidayCalendar(false);
        Set<LocalDate> h = PublicHolidayCalendar.effectivePublicHolidays(ps,
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30));
        assertEquals(1, h.size());
        assertTrue(h.contains(LocalDate.of(2026, 6, 10)));
    }
}

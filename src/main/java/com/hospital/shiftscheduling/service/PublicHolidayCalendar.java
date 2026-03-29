package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.PlanningSettings;

import java.time.LocalDate;
import java.time.Month;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Öffentliche Feiertage für die Planung: manuelle Einträge in {@link PlanningSettings}
 * plus Kalender <strong>Appenzell Ausserrhoden (CH)</strong> (Bundesfeiertage inkl. bewegliche Tage
 * und 1. Mai), damit Nacht „8W“ und die UI mit dem amtlichen Kalender übereinstimmen.
 */
public final class PublicHolidayCalendar {

    private PublicHolidayCalendar() {
    }

    /**
     * Alle relevanten Feiertage im Intervall: {@code publicHolidayDates} ∪ AR-Kalender (falls aktiv).
     */
    public static Set<LocalDate> effectivePublicHolidays(PlanningSettings settings,
                                                         LocalDate periodStart,
                                                         LocalDate periodEnd) {
        Set<LocalDate> out = new HashSet<>(parseManualDates(settings.getPublicHolidayDates()));
        if (settings.isUseAppenzellAusserrhodenHolidayCalendar()) {
            out.addAll(appenzellAusserrhoden(periodStart, periodEnd));
        }
        return out;
    }

    static Set<LocalDate> parseManualDates(List<String> raw) {
        Set<LocalDate> out = new HashSet<>();
        if (raw == null) {
            return out;
        }
        for (String s : raw) {
            if (s == null || s.isBlank()) {
                continue;
            }
            try {
                out.add(LocalDate.parse(s.trim()));
            } catch (Exception ignored) {
                // ungültiges Datum ignorieren
            }
        }
        return out;
    }

    /**
     * Appenzell Ausserrhoden: Neujahr, Karfreitag, Ostermontag, 1. Mai, Auffahrt, Pfingstmontag,
     * 1. August, Weihnachten, Stephanstag (Westosterrechnung, gregorianisch).
     */
    public static Set<LocalDate> appenzellAusserrhoden(LocalDate from, LocalDate to) {
        Set<LocalDate> set = new HashSet<>();
        if (from == null || to == null || to.isBefore(from)) {
            return set;
        }
        for (int y = from.getYear(); y <= to.getYear(); y++) {
            LocalDate easter = easterSundayWestern(y);
            addIfInRange(set, easter.minusDays(2), from, to);   // Karfreitag
            addIfInRange(set, easter.plusDays(1), from, to);   // Ostermontag
            addIfInRange(set, easter.plusDays(39), from, to);  // Auffahrt
            addIfInRange(set, easter.plusDays(50), from, to);  // Pfingstmontag
            addIfInRange(set, LocalDate.of(y, Month.JANUARY, 1), from, to);
            addIfInRange(set, LocalDate.of(y, Month.MAY, 1), from, to);
            addIfInRange(set, LocalDate.of(y, Month.AUGUST, 1), from, to);
            addIfInRange(set, LocalDate.of(y, Month.DECEMBER, 25), from, to);
            addIfInRange(set, LocalDate.of(y, Month.DECEMBER, 26), from, to);
        }
        return set;
    }

    private static void addIfInRange(Set<LocalDate> set, LocalDate d, LocalDate from, LocalDate to) {
        if (!d.isBefore(from) && !d.isAfter(to)) {
            set.add(d);
        }
    }

    /** Westliches Osterdatum (Meeus, gregorianisch ab 1583). */
    static LocalDate easterSundayWestern(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }
}

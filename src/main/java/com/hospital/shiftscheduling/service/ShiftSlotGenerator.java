package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.PlanningSettings;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Generates required slots: weekday vs weekend duty types (PEP-style), plus weekly backup.
 */
public final class ShiftSlotGenerator {

    private ShiftSlotGenerator() {
    }

    public static boolean isWeekend(LocalDate d) {
        DayOfWeek w = d.getDayOfWeek();
        return w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY;
    }

    public static List<ShiftSlot> generateSlots(LocalDate periodStart, LocalDate periodEnd,
                                                PlanningSettings settings) {
        return generateSlots(periodStart, periodEnd, settings, 1, 1);
    }

    /**
     * @param chiefLeadParallelPerWeekday parallele „9“-Slots pro Werktag (je Chefarzt/Leitender)
     * @param seniorParallelPerWeekday    parallele „1“-Slots pro Werktag (je Oberarzt)
     */
    public static List<ShiftSlot> generateSlots(LocalDate periodStart, LocalDate periodEnd,
                                                PlanningSettings settings,
                                                int chiefLeadParallelPerWeekday,
                                                int seniorParallelPerWeekday) {
        int cP = Math.max(1, chiefLeadParallelPerWeekday);
        int sP = Math.max(1, seniorParallelPerWeekday);
        List<ShiftSlot> slots = new ArrayList<>();
        Set<LocalDate> holidays = PublicHolidayCalendar.effectivePublicHolidays(settings, periodStart, periodEnd);
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            if (isWeekend(d)) {
                slots.add(residentWeekendSlot(d));
                slots.add(nightSlotWeekend(d));
            } else if (holidays.contains(d)) {
                /* Feiertag am Werktag: wie Sa/So — nur WE, Nacht „8W“, kein Tag/Spät/Stations „2“/„1A“/„3“. */
                slots.add(residentWeekendSlot(d));
                slots.add(nightSlotWeekend(d));
            } else {
                slots.add(daySlot(d));
                slots.add(lateSlot(d));
                slots.addAll(residentDepartmentSlots(d, settings));
                slots.add(nightSlot(d));
            }
        }
        if (settings.isGenerateWeeklyBackupSlots()) {
            slots.addAll(backupWeekSlots(periodStart, periodEnd));
        }
        slots.addAll(chiefLeadDaySlots(periodStart, periodEnd, cP, holidays));
        slots.addAll(seniorDaySlots(periodStart, periodEnd, sP, holidays));
        slots.addAll(hintergrundWeekdaySlots(periodStart, periodEnd, holidays));
        slots.addAll(hintergrundWeekendSlots(periodStart, periodEnd));
        slots.addAll(hintergrundPublicHolidaySlots(periodStart, periodEnd, holidays));
        return slots;
    }

    private static ShiftSlot daySlot(LocalDate d) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(7, 0));
        LocalDateTime end = LocalDateTime.of(d, LocalTime.of(16, 0));
        return slot("d-" + d + "-DAY", ShiftType.DAY_DUTY_07_16, start, end, null);
    }

    private static ShiftSlot lateSlot(LocalDate d) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(10, 30));
        LocalDateTime end = LocalDateTime.of(d, LocalTime.of(19, 0));
        return slot("d-" + d + "-LATE", ShiftType.LATE_DUTY_10_30_19, start, end, null);
    }

    private static ShiftSlot nightSlot(LocalDate d) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(19, 0));
        LocalDateTime end = LocalDateTime.of(d.plusDays(1), LocalTime.of(7, 0));
        return slot("n-" + d, ShiftType.NIGHT_DUTY_19_07, start, end, null);
    }

    /** Assistenzarzt WE „7–19“ (ein Slot pro Sa/So). */
    private static ShiftSlot residentWeekendSlot(LocalDate d) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(7, 0));
        LocalDateTime end = LocalDateTime.of(d, LocalTime.of(19, 0));
        return slot("rwe-" + d, ShiftType.RESIDENT_WEEKEND_07_19, start, end, null);
    }

    /** Mehrere Assistenzarzt-„2“-Slots (08–17) pro Werktag. */
    private static List<ShiftSlot> residentDepartmentSlots(LocalDate d, PlanningSettings settings) {
        List<ShiftSlot> list = new ArrayList<>();
        int n = settings.getResidentDepartmentSlotsPerWeekday();
        for (int i = 0; i < n; i++) {
            list.add(residentDepartmentSlot(d, i));
        }
        return list;
    }

    private static ShiftSlot residentDepartmentSlot(LocalDate d, int index) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(8, 0));
        LocalDateTime end = LocalDateTime.of(d, LocalTime.of(17, 0));
        return slot("r2-" + d + "-" + index, ShiftType.RESIDENT_DEPARTMENT_08_17, start, end, null);
    }

    /** {@code d} = Kalendertag des Dienstes (Start 19:00); ob Sa oder So — nur nach diesem Datum, nicht nach Endzeit. */
    private static ShiftSlot nightSlotWeekend(LocalDate d) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(19, 0));
        LocalDateTime end = LocalDateTime.of(d.plusDays(1), LocalTime.of(7, 0));
        return slot("n-" + d + "-WE", ShiftType.NIGHT_DUTY_WEEKEND_19_07, start, end, null);
    }

    private static List<ShiftSlot> backupWeekSlots(LocalDate periodStart, LocalDate periodEnd) {
        List<ShiftSlot> list = new ArrayList<>();
        LocalDate monday = periodStart.with(DayOfWeek.MONDAY);
        for (; !monday.isAfter(periodEnd); monday = monday.plusWeeks(1)) {
            LocalDateTime start = monday.atStartOfDay();
            LocalDateTime end = monday.plusDays(6).atTime(23, 59, 59);
            list.add(slot("b-" + monday, ShiftType.BACKUP_ON_CALL_WEEK, start, end, monday.atStartOfDay()));
        }
        return list;
    }

    /** Mo–Fr 08:00–17:00 — Chefarzt / Leitender (PEP „9“), mehrere parallele Zeilen. */
    private static List<ShiftSlot> chiefLeadDaySlots(LocalDate periodStart, LocalDate periodEnd, int parallel,
                                                    Set<LocalDate> holidays) {
        List<ShiftSlot> list = new ArrayList<>();
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            if (!isWeekend(d) && !holidays.contains(d)) {
                for (int i = 0; i < parallel; i++) {
                    list.add(chiefLeadDaySlot(d, i));
                }
            }
        }
        return list;
    }

    private static ShiftSlot chiefLeadDaySlot(LocalDate d, int index) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(8, 0));
        LocalDateTime end = LocalDateTime.of(d, LocalTime.of(17, 0));
        return slot("cld-" + d + "-" + index, ShiftType.CHIEF_LEAD_DAY_08_17, start, end, null);
    }

    /** Mo–Fr 08:00–17:00 — Oberarzt (PEP „1“), mehrere parallele Zeilen. */
    private static List<ShiftSlot> seniorDaySlots(LocalDate periodStart, LocalDate periodEnd, int parallel,
                                                 Set<LocalDate> holidays) {
        List<ShiftSlot> list = new ArrayList<>();
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            if (!isWeekend(d) && !holidays.contains(d)) {
                for (int i = 0; i < parallel; i++) {
                    list.add(seniorDaySlot(d, i));
                }
            }
        }
        return list;
    }

    private static ShiftSlot seniorDaySlot(LocalDate d, int index) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(8, 0));
        LocalDateTime end = LocalDateTime.of(d, LocalTime.of(17, 0));
        return slot("sen-" + d + "-" + index, ShiftType.SENIOR_DAY_08_17, start, end, null);
    }

    /** H1: Mo–Fr 18:00 bis Folgetag 08:00. */
    private static List<ShiftSlot> hintergrundWeekdaySlots(LocalDate periodStart, LocalDate periodEnd,
                                                           Set<LocalDate> holidays) {
        List<ShiftSlot> list = new ArrayList<>();
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            if (!isWeekend(d) && !holidays.contains(d)) {
                list.add(hintergrundWeekdaySlot(d));
            }
        }
        return list;
    }

    private static ShiftSlot hintergrundWeekdaySlot(LocalDate d) {
        LocalDateTime start = LocalDateTime.of(d, LocalTime.of(18, 0));
        LocalDateTime end = LocalDateTime.of(d.plusDays(1), LocalTime.of(8, 0));
        return slot("h1-" + d, ShiftType.HINTERGRUND_WEEKDAY, start, end, null);
    }

    /** H2: je Wochenende Sa 08:00–So 20:00 (Anzeige auf Sa und So). */
    private static List<ShiftSlot> hintergrundWeekendSlots(LocalDate periodStart, LocalDate periodEnd) {
        List<ShiftSlot> list = new ArrayList<>();
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            if (d.getDayOfWeek() == DayOfWeek.SATURDAY) {
                LocalDate sun = d.plusDays(1);
                if (sun.isAfter(periodEnd)) {
                    continue;
                }
                LocalDateTime start = LocalDateTime.of(d, LocalTime.of(8, 0));
                LocalDateTime end = LocalDateTime.of(sun, LocalTime.of(20, 0));
                list.add(slot("h2-" + d, ShiftType.HINTERGRUND_WEEKEND, start, end, d.atStartOfDay()));
            }
        }
        return list;
    }

    /**
     * H2 an gesetzlichen Feiertagen auf einem Werktag (ein Tag 08:00–20:00), wie Wochenende-H2 pro Kalendertag.
     */
    private static List<ShiftSlot> hintergrundPublicHolidaySlots(LocalDate periodStart, LocalDate periodEnd,
                                                                 Set<LocalDate> holidays) {
        List<ShiftSlot> list = new ArrayList<>();
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            if (isWeekend(d) || !holidays.contains(d)) {
                continue;
            }
            LocalDateTime start = LocalDateTime.of(d, LocalTime.of(8, 0));
            LocalDateTime end = LocalDateTime.of(d, LocalTime.of(20, 0));
            list.add(slot("h2-ph-" + d, ShiftType.HINTERGRUND_WEEKEND, start, end, d.atStartOfDay()));
        }
        return list;
    }

    private static ShiftSlot slot(String id, ShiftType type, LocalDateTime start, LocalDateTime end,
                                  LocalDateTime weekAnchor) {
        ShiftSlot s = new ShiftSlot(id, type, start, end);
        s.setWeekAnchor(weekAnchor);
        return s;
    }
}

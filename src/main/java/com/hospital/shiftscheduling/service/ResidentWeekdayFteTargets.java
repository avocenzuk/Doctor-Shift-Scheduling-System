package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.FteRules;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.rules.ResidentWeCompensatoryRules;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Assistenz: Soll-Anzahl Werktage (Mo–Fr, ohne Feiertage) mit Stations-/Tagschicht „1A“, „2“, „3“ pro ISO-Woche
 * nach FTE, minus {@link ResidentWeCompensatoryRules Ko}-Werktage bei WE (nicht allein in Abteilung).
 */
public final class ResidentWeekdayFteTargets {

    private ResidentWeekdayFteTargets() {
    }

    public static boolean countsTowardWeekdayDeptQuota(ShiftType t) {
        return t == ShiftType.RESIDENT_DEPARTMENT_08_17
                || t == ShiftType.DAY_DUTY_07_16
                || t == ShiftType.LATE_DUTY_10_30_19;
    }

    /**
     * Mo–Fr dieser ISO-Woche im Planzeitraum, ohne gesetzliche Feiertage (an denen keine 1A/2/3-Slots sind).
     */
    public static int weekdaysMoFrInPeriodForIsoWeek(LocalDate weekMonday,
                                                     LocalDate periodStart,
                                                     LocalDate periodEnd,
                                                     Set<LocalDate> publicHolidays) {
        Set<LocalDate> ph = publicHolidays != null ? publicHolidays : Set.of();
        int n = 0;
        for (int i = 0; i < 5; i++) {
            LocalDate d = weekMonday.plusDays(i);
            if (!d.isBefore(periodStart) && !d.isAfter(periodEnd) && !ph.contains(d)) {
                n++;
            }
        }
        return n;
    }

    /**
     * Verschiedene Kalendertage Mo–Fr in der Woche von {@code weekMonday} mit mind. einer „1A“/„2“/„3“-Schicht.
     */
    public static int distinctWeekdayQuotaDaysInWeek(String doctorId,
                                                       LocalDate weekMonday,
                                                       LocalDate periodStart,
                                                       LocalDate periodEnd,
                                                       List<Assignment> assignments,
                                                       Map<String, ShiftSlot> slotById,
                                                       Set<LocalDate> publicHolidays) {
        Set<LocalDate> days = new HashSet<>();
        for (Assignment a : assignments) {
            if (!a.getDoctorId().equals(doctorId)) {
                continue;
            }
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null || !countsTowardWeekdayDeptQuota(s.getShiftType())) {
                continue;
            }
            LocalDate d = s.getStart().toLocalDate();
            DayOfWeek dow = d.getDayOfWeek();
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
                continue;
            }
            if (d.isBefore(weekMonday) || d.isAfter(weekMonday.plusDays(4))) {
                continue;
            }
            if (d.isBefore(periodStart) || d.isAfter(periodEnd)) {
                continue;
            }
            if (publicHolidays != null && publicHolidays.contains(d)) {
                continue;
            }
            days.add(d);
        }
        return days.size();
    }

    /**
     * Soll für diese ISO-Woche: FTE × Werktage im Schnittfenster, abzüglich Ko-Tage (Mo–Fr) durch WE.
     */
    public static int weekdayQuotaTarget(Doctor d,
                                         LocalDate weekMonday,
                                         LocalDate periodStart,
                                         LocalDate periodEnd,
                                         List<Assignment> assignments,
                                         Map<String, ShiftSlot> slotById,
                                         List<Doctor> roster,
                                         Set<LocalDate> publicHolidays) {
        if (d.getRole() != Role.RESIDENT_DOCTOR || !d.isActive()) {
            return 0;
        }
        int window = weekdaysMoFrInPeriodForIsoWeek(weekMonday, periodStart, periodEnd, publicHolidays);
        if (window <= 0) {
            return 0;
        }
        int base = FteRules.expectedWeekdaySelections(d.getFte());
        int scaled = (int) Math.round(base * (window / 5.0));
        int koDays = countKoWeekdaysMonFriInIsoWeek(d, weekMonday, periodStart, periodEnd,
                assignments, slotById, roster, publicHolidays);
        return Math.max(0, scaled - koDays);
    }

    private static int countKoWeekdaysMonFriInIsoWeek(Doctor d,
                                                       LocalDate weekMonday,
                                                       LocalDate periodStart,
                                                       LocalDate periodEnd,
                                                       List<Assignment> assignments,
                                                       Map<String, ShiftSlot> slotById,
                                                       List<Doctor> roster,
                                                       Set<LocalDate> publicHolidays) {
        if (ResidentWeCompensatoryRules.isSoleResidentInSharedDepartments(d, roster)) {
            return 0;
        }
        Set<LocalDate> kos = new HashSet<>();
        for (Assignment a : assignments) {
            if (!a.getDoctorId().equals(d.getId())) {
                continue;
            }
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null || s.getShiftType() != ShiftType.RESIDENT_WEEKEND_07_19) {
                continue;
            }
            LocalDate weDay = s.getStart().toLocalDate();
            List<LocalDate> cand = ResidentWeCompensatoryRules.compensatoryWeekdayCandidates(weDay, periodStart,
                    periodEnd);
            if (cand.isEmpty()) {
                continue;
            }
            LocalDate ko = ResidentWeCompensatoryRules.pickCompensatoryWeekday(d, weDay, cand, assignments, slotById,
                    d.getId(), roster);
            if (ko.isBefore(weekMonday) || ko.isAfter(weekMonday.plusDays(4))) {
                continue;
            }
            if (ko.isBefore(periodStart) || ko.isAfter(periodEnd)) {
                continue;
            }
            if (publicHolidays != null && publicHolidays.contains(ko)) {
                continue;
            }
            kos.add(ko);
        }
        return kos.size();
    }

    /** Alle ISO-Montage, die den Zeitraum schneiden (für Audits). */
    public static Set<LocalDate> isoWeekMondaysIntersecting(LocalDate periodStart, LocalDate periodEnd) {
        Set<LocalDate> set = new HashSet<>();
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            set.add(d.with(DayOfWeek.MONDAY));
        }
        return set;
    }
}

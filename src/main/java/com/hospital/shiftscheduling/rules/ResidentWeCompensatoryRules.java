package com.hospital.shiftscheduling.rules;

import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.FteRules;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.i18n.Messages;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Assistenz-WE: ein freier Ko-Werktag (Kompensation, gleiche Logik wie im Bericht).
 */
public final class ResidentWeCompensatoryRules {

    public static final String COMPENSATORY_DAY_LABEL = Messages.get("compensatory.day.label");

    private ResidentWeCompensatoryRules() {
    }

    /**
     * @return null wenn für diesen Assistenzarzt alle WE im Plan einen freien Ko-Tag haben (oder Ko entfällt);
     *         sonst Verletzungsgrund
     */
    public static String koInvariantViolation(Doctor doctor, List<Assignment> assignments,
                                              Map<String, ShiftSlot> slotById,
                                              List<Doctor> roster,
                                              LocalDate periodStart, LocalDate periodEnd) {
        if (doctor.getRole() != Role.RESIDENT_DOCTOR || !doctor.isActive()) {
            return null;
        }
        if (roster == null || periodStart == null || periodEnd == null) {
            return null;
        }
        for (Assignment a : assignments) {
            if (!a.getDoctorId().equals(doctor.getId())) {
                continue;
            }
            ShiftSlot ex = slotById.get(a.getShiftSlotId());
            if (ex == null || ex.getShiftType() != ShiftType.RESIDENT_WEEKEND_07_19) {
                continue;
            }
            if (isSoleResidentInSharedDepartments(doctor, roster)) {
                continue;
            }
            LocalDate weDay = ex.getStart().toLocalDate();
            List<LocalDate> candidates = compensatoryWeekdayCandidates(weDay, periodStart, periodEnd);
            if (candidates.isEmpty()) {
                continue;
            }
            LocalDate ko = pickCompensatoryWeekday(doctor, weDay, candidates, assignments, slotById,
                    doctor.getId(), roster);
            for (Assignment b : assignments) {
                if (!b.getDoctorId().equals(doctor.getId())) {
                    continue;
                }
                ShiftSlot o = slotById.get(b.getShiftSlotId());
                if (o == null || o.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19) {
                    continue;
                }
                if (slotCoversCalendarDay(o, ko)) {
                    return Messages.get("ko.violation", weDay, COMPENSATORY_DAY_LABEL, ko);
                }
            }
        }
        return null;
    }

    public static boolean departmentsOverlap(Doctor a, Doctor b) {
        if (a.getDepartmentIds() == null || b.getDepartmentIds() == null) {
            return false;
        }
        return a.getDepartmentIds().stream().anyMatch(id -> b.getDepartmentIds().contains(id));
    }

    public static boolean isSoleResidentInSharedDepartments(Doctor d, List<Doctor> doctors) {
        if (d.getDepartmentIds() == null || d.getDepartmentIds().isEmpty()) {
            return false;
        }
        return doctors.stream()
                .filter(x -> x.isActive() && x.getRole() == Role.RESIDENT_DOCTOR && !x.getId().equals(d.getId()))
                .noneMatch(x -> departmentsOverlap(d, x));
    }

    public static boolean countsAsAssistenzDepartmentDuty(ShiftType t) {
        return t == ShiftType.RESIDENT_DEPARTMENT_08_17
                || t == ShiftType.DAY_DUTY_07_16
                || t == ShiftType.LATE_DUTY_10_30_19;
    }

    public static boolean hasColleagueInSharedDeptOnDay(Doctor doc, LocalDate day, String selfId,
                                                        List<Assignment> assignments,
                                                        Map<String, ShiftSlot> slotById,
                                                        List<Doctor> doctors) {
        for (Doctor other : doctors) {
            if (!other.isActive() || other.getRole() != Role.RESIDENT_DOCTOR || other.getId().equals(selfId)) {
                continue;
            }
            if (!departmentsOverlap(doc, other)) {
                continue;
            }
            for (Assignment as : assignments) {
                if (!as.getDoctorId().equals(other.getId())) {
                    continue;
                }
                ShiftSlot sl = slotById.get(as.getShiftSlotId());
                if (sl == null || !slotCoversCalendarDay(sl, day)) {
                    continue;
                }
                if (countsAsAssistenzDepartmentDuty(sl.getShiftType())) {
                    return true;
                }
            }
        }
        return false;
    }

    public static List<LocalDate> compensatoryWeekdayCandidates(LocalDate weDay,
                                                                LocalDate periodStart, LocalDate periodEnd) {
        LocalDate mon = weDay.with(DayOfWeek.MONDAY);
        LinkedHashSet<LocalDate> set = new LinkedHashSet<>();
        for (int i = 0; i < 5; i++) {
            LocalDate d = mon.plusDays(i);
            if (!d.isBefore(periodStart) && !d.isAfter(periodEnd)) {
                set.add(d);
            }
        }
        if (weDay.getDayOfWeek() == DayOfWeek.SUNDAY) {
            LocalDate monAfter = weDay.plusDays(1);
            if (!monAfter.isBefore(periodStart) && !monAfter.isAfter(periodEnd)
                    && monAfter.getDayOfWeek() == DayOfWeek.MONDAY) {
                set.add(monAfter);
            }
        }
        if (weDay.getDayOfWeek() == DayOfWeek.SATURDAY) {
            LocalDate monAfterWeekend = weDay.plusDays(2);
            if (!monAfterWeekend.isBefore(periodStart) && !monAfterWeekend.isAfter(periodEnd)
                    && monAfterWeekend.getDayOfWeek() == DayOfWeek.MONDAY) {
                set.add(monAfterWeekend);
            }
        }
        return new ArrayList<>(set);
    }

    public static LocalDate pickCompensatoryWeekday(Doctor doc, LocalDate weDay, List<LocalDate> candidates,
                                                    List<Assignment> assignments,
                                                    Map<String, ShiftSlot> slotById,
                                                    String doctorId, List<Doctor> doctors) {
        LocalDate friBefore = null;
        LocalDate monAfterWeekend = null;
        if (weDay.getDayOfWeek() == DayOfWeek.SATURDAY) {
            friBefore = weDay.minusDays(1);
            monAfterWeekend = weDay.plusDays(2);
        } else if (weDay.getDayOfWeek() == DayOfWeek.SUNDAY) {
            friBefore = weDay.minusDays(2);
            monAfterWeekend = weDay.plusDays(1);
        }

        List<LocalDate> preferred = new ArrayList<>();
        if (monAfterWeekend != null && candidates.contains(monAfterWeekend)
                && hasColleagueInSharedDeptOnDay(doc, monAfterWeekend, doctorId, assignments, slotById, doctors)) {
            preferred.add(monAfterWeekend);
        }
        if (friBefore != null && candidates.contains(friBefore)
                && hasColleagueInSharedDeptOnDay(doc, friBefore, doctorId, assignments, slotById, doctors)) {
            preferred.add(friBefore);
        }

        List<LocalDate> pool = preferred.isEmpty() ? candidates : preferred;
        /* Keine Abstimmung über „max. andere Assist.“ — fremde Dienste bleiben unberührt.
         * Teilzeit: Ko möglichst an einem Mo–Fr-Tag außerhalb der gewählten Werktage (4-Tage-Woche). */
        return pool.stream()
                .min(Comparator
                        .comparingInt((LocalDate c) -> koDayPenaltyVersusPartTimePrefs(doc, c))
                        .thenComparingInt(c -> compensatoryTieBreak(c, weDay))
                        .thenComparing(c -> c))
                .orElse(candidates.get(0));
    }

    /**
     * 0 = gut (Ko an „freiem“ Werktag für Teilzeit); 1 = Ko fällt auf gewählten Arbeitstag.
     */
    private static int koDayPenaltyVersusPartTimePrefs(Doctor doc, LocalDate c) {
        if (FteRules.isFullTime(doc.getFte())) {
            return 0;
        }
        if (doc.getPreferredWeekdays() == null || doc.getPreferredWeekdays().isEmpty()) {
            return 0;
        }
        return doc.getPreferredWeekdays().contains(c.getDayOfWeek().name()) ? 1 : 0;
    }

    public static String compensatoryChoiceNote(Doctor doc, LocalDate weDay, LocalDate chosen,
                                                  List<Assignment> assignments,
                                                  Map<String, ShiftSlot> slotById,
                                                  String doctorId, List<Doctor> doctors) {
        LocalDate friBefore = weDay.getDayOfWeek() == DayOfWeek.SATURDAY ? weDay.minusDays(1)
                : (weDay.getDayOfWeek() == DayOfWeek.SUNDAY ? weDay.minusDays(2) : null);
        LocalDate monAfter = weDay.getDayOfWeek() == DayOfWeek.SATURDAY ? weDay.plusDays(2)
                : (weDay.getDayOfWeek() == DayOfWeek.SUNDAY ? weDay.plusDays(1) : null);
        if (chosen.equals(monAfter) && monAfter != null
                && hasColleagueInSharedDeptOnDay(doc, monAfter, doctorId, assignments, slotById, doctors)) {
            return Messages.get("ko.note_after_we");
        }
        if (chosen.equals(friBefore) && friBefore != null
                && hasColleagueInSharedDeptOnDay(doc, friBefore, doctorId, assignments, slotById, doctors)) {
            return Messages.get("ko.note_before_we");
        }
        return Messages.get("ko.note_calendar");
    }

    private static int compensatoryTieBreak(LocalDate c, LocalDate weDay) {
        if (weDay.getDayOfWeek() == DayOfWeek.SATURDAY) {
            if (c.equals(weDay.minusDays(1))) {
                return 0;
            }
            if (c.equals(weDay.plusDays(2))) {
                return 1;
            }
        }
        if (weDay.getDayOfWeek() == DayOfWeek.SUNDAY) {
            if (c.equals(weDay.plusDays(1))) {
                return 0;
            }
            if (c.equals(weDay.minusDays(2))) {
                return 1;
            }
        }
        return 2;
    }

    public static boolean slotCoversCalendarDay(ShiftSlot s, LocalDate d) {
        LocalDate from = s.getStart().toLocalDate();
        LocalDate to = s.getEnd().toLocalDate();
        return !d.isBefore(from) && !d.isAfter(to);
    }

    public static int countOtherResidentsOnDuty(List<Assignment> assignments,
                                                Map<String, ShiftSlot> slotById,
                                                String excludeDoctorId,
                                                LocalDate d,
                                                List<Doctor> doctors) {
        Set<String> residentIds = doctors.stream()
                .filter(x -> x.getRole() == Role.RESIDENT_DOCTOR && x.isActive())
                .map(Doctor::getId)
                .collect(Collectors.toSet());
        Set<String> onDuty = new HashSet<>();
        for (Assignment a : assignments) {
            if (a.getDoctorId().equals(excludeDoctorId)) {
                continue;
            }
            if (!residentIds.contains(a.getDoctorId())) {
                continue;
            }
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null) {
                continue;
            }
            if (slotCoversCalendarDay(s, d)) {
                onDuty.add(a.getDoctorId());
            }
        }
        return onDuty.size();
    }
}

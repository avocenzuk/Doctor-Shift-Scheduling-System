package com.hospital.shiftscheduling.validation;

import com.hospital.shiftscheduling.model.Absence;
import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.PlanningSettings;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.model.FteRules;
import com.hospital.shiftscheduling.model.Violation;
import com.hospital.shiftscheduling.i18n.Messages;
import com.hospital.shiftscheduling.rules.ResidentWeCompensatoryRules;
import com.hospital.shiftscheduling.service.PublicHolidayCalendar;
import com.hospital.shiftscheduling.service.ResidentWeekdayFteTargets;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates organisational and labour-law constraints for candidates and for completed schedules.
 */
public final class ConstraintChecker {

    private ConstraintChecker() {
    }

    /**
     * Assistenz-WE (Sa/So 07–19): Abwesenheit zählt nur am <strong>Diensttag</strong> der WE-Schicht.
     * Ferien nur Fr oder nur So (Intervall ohne Sa) blockiert ein Sa-WE nicht.
     */
    public static boolean isAbsentOnSlot(Doctor doctor, ShiftSlot slot, List<Absence> absences) {
        LocalDate from = slot.getStart().toLocalDate();
        LocalDate to = slot.getEnd().toLocalDate();
        if (slot.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19) {
            LocalDate dutyDay = from;
            for (Absence a : absences) {
                if (a.getDoctorId().equals(doctor.getId()) && a.overlaps(dutyDay)) {
                    return true;
                }
            }
            return false;
        }
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            for (Absence a : absences) {
                if (a.getDoctorId().equals(doctor.getId()) && a.overlaps(d)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean isEligible(Doctor doctor, ShiftSlot slot) {
        if (!doctor.isActive()) {
            return false;
        }
        if (!doctor.getEligibleShiftTypes().contains(slot.getShiftType())) {
            return false;
        }
        ShiftType t = slot.getShiftType();
        /* Assistenz „1“ (Frühdienst): nur Assistenzarzt — nicht mit Oberarzt-Stations „1“ verwechseln. */
        if (t == ShiftType.DAY_DUTY_07_16 && doctor.getRole() != Role.RESIDENT_DOCTOR) {
            return false;
        }
        if (t == ShiftType.DAY_DUTY_WEEKEND_07_16 && doctor.getRole() != Role.RESIDENT_DOCTOR) {
            return false;
        }
        if ((t == ShiftType.LATE_DUTY_10_30_19 || t == ShiftType.LATE_DUTY_WEEKEND_10_30_19)
                && doctor.getRole() != Role.RESIDENT_DOCTOR) {
            return false;
        }
        if ((t == ShiftType.RESIDENT_DEPARTMENT_08_17 || t == ShiftType.RESIDENT_WEEKEND_07_19)
                && doctor.getRole() != Role.RESIDENT_DOCTOR) {
            return false;
        }
        return true;
    }

    /**
     * @return null if assignment is valid, otherwise a rejection reason
     */
    public static String validateAssignment(Doctor doctor, ShiftSlot slot,
                                            List<Assignment> tentative,
                                            Map<String, ShiftSlot> slotById,
                                            List<Absence> absences,
                                            PlanningSettings settings) {
        return validateAssignment(doctor, slot, tentative, slotById, absences, settings,
                false, false, false, false, null, null, null);
    }

    /**
     * Wie {@link #validateAssignment(Doctor, ShiftSlot, List, Map, List, PlanningSettings)} mit
     * Assistenz-{@link ResidentWeCompensatoryRules Ko}-Pflicht relativ Planzeitraum.
     */
    public static String validateAssignment(Doctor doctor, ShiftSlot slot,
                                            List<Assignment> tentative,
                                            Map<String, ShiftSlot> slotById,
                                            List<Absence> absences,
                                            PlanningSettings settings,
                                            List<Doctor> planningRoster,
                                            LocalDate planningPeriodStart,
                                            LocalDate planningPeriodEnd) {
        return validateAssignment(doctor, slot, tentative, slotById, absences, settings,
                false, false, false, false, planningRoster, planningPeriodStart, planningPeriodEnd);
    }

    /**
     * @param relaxMandatoryResidentWeekendWe bei Assist.-WE: Mindestpause/Wochenstunden auslassen
     *                                (nur für Pflichtbesetzung Sa/So), sonst wie {@link #validateAssignment}
     */
    public static String validateAssignment(Doctor doctor, ShiftSlot slot,
                                            List<Assignment> tentative,
                                            Map<String, ShiftSlot> slotById,
                                            List<Absence> absences,
                                            PlanningSettings settings,
                                            boolean relaxMandatoryResidentWeekendWe) {
        return validateAssignment(doctor, slot, tentative, slotById, absences, settings,
                relaxMandatoryResidentWeekendWe, false, false, false, null, null, null);
    }

    /**
     * @param relaxHintergrundMandatoryBlock Pflichtblock H1+H2+PEP: bei true nur wöchentliche Stundenobergrenze
     *                                       und Werktags-Präferenz (Teilzeit) lockern — zwei aufeinanderfolgende
     *                                       Hintergrund-Wochen pro Arzt werden immer noch geprüft, wenn in den
     *                                       Einstellungen aktiviert.
     */
    public static String validateAssignment(Doctor doctor, ShiftSlot slot,
                                            List<Assignment> tentative,
                                            Map<String, ShiftSlot> slotById,
                                            List<Absence> absences,
                                            PlanningSettings settings,
                                            boolean relaxMandatoryResidentWeekendWe,
                                            boolean relaxHintergrundMandatoryBlock) {
        return validateAssignment(doctor, slot, tentative, slotById, absences, settings,
                relaxMandatoryResidentWeekendWe, relaxHintergrundMandatoryBlock, false, false,
                null, null, null);
    }

    /**
     * @param relaxMandatoryNightDuty Pflicht-Nacht (8/8W): Mindestpause und Wochenstunden lockern
     *                                (Nachbesetzung, wenn Nachtärzte/Assistenz sonst nicht passen).
     */
    public static String validateAssignment(Doctor doctor, ShiftSlot slot,
                                            List<Assignment> tentative,
                                            Map<String, ShiftSlot> slotById,
                                            List<Absence> absences,
                                            PlanningSettings settings,
                                            boolean relaxMandatoryResidentWeekendWe,
                                            boolean relaxHintergrundMandatoryBlock,
                                            boolean relaxMandatoryNightDuty) {
        return validateAssignment(doctor, slot, tentative, slotById, absences, settings,
                relaxMandatoryResidentWeekendWe, relaxHintergrundMandatoryBlock, relaxMandatoryNightDuty, false,
                null, null, null);
    }

    /**
     * @param relaxConsecutiveHintergrundWeeks bei Pflicht-Hintergrund: Sperre „zwei Hintergrund-Wochen direkt
     *                                       hintereinander“ aufheben (sonst bleiben Kalenderwochen leer).
     */
    public static String validateAssignment(Doctor doctor, ShiftSlot slot,
                                            List<Assignment> tentative,
                                            Map<String, ShiftSlot> slotById,
                                            List<Absence> absences,
                                            PlanningSettings settings,
                                            boolean relaxMandatoryResidentWeekendWe,
                                            boolean relaxHintergrundMandatoryBlock,
                                            boolean relaxMandatoryNightDuty,
                                            boolean relaxConsecutiveHintergrundWeeks) {
        return validateAssignment(doctor, slot, tentative, slotById, absences, settings,
                relaxMandatoryResidentWeekendWe, relaxHintergrundMandatoryBlock, relaxMandatoryNightDuty,
                relaxConsecutiveHintergrundWeeks, null, null, null);
    }

    /**
     * Vollständige Validierung inkl. Assistenz-Ko-Tag nach WE (wenn Roster und Zeitraum gesetzt).
     */
    public static String validateAssignment(Doctor doctor, ShiftSlot slot,
                                            List<Assignment> tentative,
                                            Map<String, ShiftSlot> slotById,
                                            List<Absence> absences,
                                            PlanningSettings settings,
                                            boolean relaxMandatoryResidentWeekendWe,
                                            boolean relaxHintergrundMandatoryBlock,
                                            boolean relaxMandatoryNightDuty,
                                            boolean relaxConsecutiveHintergrundWeeks,
                                            List<Doctor> planningRoster,
                                            LocalDate planningPeriodStart,
                                            LocalDate planningPeriodEnd) {
        if (!isEligible(doctor, slot)) {
            return Messages.get("constraint.not_eligible");
        }
        if (isAbsentOnSlot(doctor, slot, absences)) {
            return Messages.get("constraint.absent_on_shift");
        }
        /* Teilzeit: Mo–Fr-Präferenz gilt nicht für den automatischen H1+H2+PEP-Vollblock (Teilzeit darf
         * Hintergrund die ganze Woche). */
        if (!isSlotOnPreferredDay(doctor, slot) && !relaxHintergrundMandatoryBlock) {
            return Messages.get("constraint.not_preferred_day");
        }
        for (Assignment a : tentative) {
            if (a.getShiftSlotId().equals(slot.getId()) && !a.getDoctorId().equals(doctor.getId())) {
                return Messages.get("constraint.slot_taken");
            }
        }
        boolean relaxWe = relaxMandatoryResidentWeekendWe
                && doctor.getRole() == Role.RESIDENT_DOCTOR
                && slot.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19;
        boolean relaxNightDuty = relaxMandatoryNightDuty
                && (slot.getShiftType() == ShiftType.NIGHT_DUTY_19_07
                || slot.getShiftType() == ShiftType.NIGHT_DUTY_WEEKEND_19_07);
        boolean relaxRestOrWeek = relaxWe || relaxNightDuty;
        List<ShiftSlot> doctorSlots = new ArrayList<>();
        for (Assignment a : tentative) {
            if (a.getDoctorId().equals(doctor.getId())) {
                doctorSlots.add(Objects.requireNonNull(slotById.get(a.getShiftSlotId())));
            }
        }
        doctorSlots.add(slot);
        for (int i = 0; i < doctorSlots.size(); i++) {
            for (int j = i + 1; j < doctorSlots.size(); j++) {
                if (doctorSlots.get(i).overlaps(doctorSlots.get(j))) {
                    return Messages.get("constraint.overlap");
                }
            }
        }
        doctorSlots.sort((a, b) -> a.getStart().compareTo(b.getStart()));
        if (!relaxRestOrWeek) {
            for (int i = 0; i < doctorSlots.size() - 1; i++) {
                ShiftSlot cur = doctorSlots.get(i);
                ShiftSlot next = doctorSlots.get(i + 1);
                if (isRelaxedHintergrundDayRest(doctor, cur, next)) {
                    continue;
                }
                Duration gap = Duration.between(cur.getEnd(), next.getStart());
                if (!gap.isNegative() && gap.toHours() < settings.getMinRestHoursBetweenDuties()) {
                    return Messages.get("constraint.rest");
                }
            }
        }
        if (!doctor.isTrustBasedWorkingTime() && !relaxRestOrWeek && !relaxHintergrundMandatoryBlock) {
            String wk = weekKey(slot.getStart());
            double weekSum = equivalentHours(slot, settings);
            for (Assignment a : tentative) {
                if (!a.getDoctorId().equals(doctor.getId())) {
                    continue;
                }
                ShiftSlot s = slotById.get(a.getShiftSlotId());
                if (s != null && weekKey(s.getStart()).equals(wk)) {
                    weekSum += equivalentHours(s, settings);
                }
            }
            if (weekSum > effectiveWeeklyHourCap(doctor, settings)) {
                return Messages.get("constraint.week_hours");
            }
        }
        if (settings.isProhibitConsecutiveBackupWeeks()
                && !relaxConsecutiveHintergrundWeeks
                && isConsecutiveWeekBlockType(slot.getShiftType())) {
            LocalDate thisWeek = slot.getStart().toLocalDate().with(java.time.DayOfWeek.MONDAY);
            for (Assignment a : tentative) {
                if (!a.getDoctorId().equals(doctor.getId())) {
                    continue;
                }
                ShiftSlot other = slotById.get(a.getShiftSlotId());
                if (other != null && isConsecutiveWeekBlockType(other.getShiftType())) {
                    LocalDate otherWeek = other.getStart().toLocalDate().with(java.time.DayOfWeek.MONDAY);
                    if (Math.abs(thisWeek.toEpochDay() - otherWeek.toEpochDay()) == 7) {
                        return Messages.get("constraint.consecutive_backup");
                    }
                }
            }
        }
        List<Assignment> future = new ArrayList<>(tentative);
        future.add(new Assignment(doctor.getId(), slot.getId()));
        if (planningRoster != null && planningPeriodStart != null && planningPeriodEnd != null) {
            String koErr = ResidentWeCompensatoryRules.koInvariantViolation(doctor, future, slotById,
                    planningRoster, planningPeriodStart, planningPeriodEnd);
            if (koErr != null) {
                return koErr;
            }
        }
        return null;
    }

    private static boolean isSlotOnPreferredDay(Doctor doctor, ShiftSlot slot) {
        if (FteRules.isFullTime(doctor.getFte())) {
            return true;
        }
        ShiftType t = slot.getShiftType();
        LocalDate startDay = slot.getStart().toLocalDate();
        /* H1/H2: Pflichtblock — Teilzeit-Werktagswahl (Mo–Fr) gilt nicht für Hintergrund. */
        if (t == ShiftType.HINTERGRUND_WEEKDAY || t == ShiftType.HINTERGRUND_WEEKEND) {
            return true;
        }
        /* Teilzeit: WE/8W nur Sa/So — nicht über Werktags-Präferenz sperren. */
        if ((t == ShiftType.RESIDENT_WEEKEND_07_19 || t == ShiftType.NIGHT_DUTY_WEEKEND_19_07)
                && isWeekendCalendarDay(startDay)) {
            return true;
        }
        if (doctor.getPreferredWeekdays().isEmpty()) {
            return false;
        }
        return doctor.isPreferredStartDay(slot.getStart().getDayOfWeek());
    }

    private static boolean isWeekendCalendarDay(LocalDate d) {
        DayOfWeek w = d.getDayOfWeek();
        return w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY;
    }

    /** Ohne Vertrauenszeit: min(global cap, Referenz-Vollzeit × FTE). */
    private static double effectiveWeeklyHourCap(Doctor doctor, PlanningSettings settings) {
        return Math.min(settings.getMaxWeeklyWorkingHours(),
                settings.getReferenceFullTimeWeeklyHours() * doctor.getFte());
    }

    /** Pikett-Woche oder Hintergrund (H1 und/oder H2) — zwei Kalenderwochen nacheinander derselbe Arzt verboten. */
    private static boolean isConsecutiveWeekBlockType(ShiftType t) {
        return t == ShiftType.BACKUP_ON_CALL_WEEK
                || t == ShiftType.HINTERGRUND_WEEKDAY
                || t == ShiftType.HINTERGRUND_WEEKEND;
    }

    /**
     * Chefarzt/Leitender („9“) und Oberarzt („1“): 17:00 → H1 18:00; H1-Ende 08:00 → Tag 08:00;
     * Freitag H1 → Samstag H2 an derselben Uhrzeit.
     */
    private static boolean isRelaxedHintergrundDayRest(Doctor doctor, ShiftSlot cur, ShiftSlot next) {
        Role r = doctor.getRole();
        ShiftType a = cur.getShiftType();
        ShiftType b = next.getShiftType();
        /* Aufeinanderfolgende H1-Nächte (Mo–Do/Fr): Ende 08:00 → nächster H1 18:00 am selben Kalendertag
         * (faktisch ein zusammenhängender Hintergrundblock; 10h Pause sind fachlich ok, Mindestpause 11h greift nicht). */
        if (a == ShiftType.HINTERGRUND_WEEKDAY && b == ShiftType.HINTERGRUND_WEEKDAY) {
            return cur.getEnd().toLocalTime().equals(LocalTime.of(8, 0))
                    && next.getStart().toLocalTime().equals(LocalTime.of(18, 0))
                    && cur.getEnd().toLocalDate().equals(next.getStart().toLocalDate());
        }
        boolean chiefLead = r == Role.CHIEF_PHYSICIAN || r == Role.LEAD_PHYSICIAN;
        boolean oberarzt = r == Role.SENIOR_DOCTOR;
        if (!chiefLead && !oberarzt) {
            return false;
        }
        if ((chiefLead && a == ShiftType.CHIEF_LEAD_DAY_08_17 && b == ShiftType.HINTERGRUND_WEEKDAY)
                || (oberarzt && a == ShiftType.SENIOR_DAY_08_17 && b == ShiftType.HINTERGRUND_WEEKDAY)) {
            return cur.getEnd().toLocalTime().equals(LocalTime.of(17, 0))
                    && next.getStart().toLocalTime().equals(LocalTime.of(18, 0))
                    && cur.getEnd().toLocalDate().equals(next.getStart().toLocalDate());
        }
        if (a == ShiftType.HINTERGRUND_WEEKDAY
                && ((chiefLead && b == ShiftType.CHIEF_LEAD_DAY_08_17)
                || (oberarzt && b == ShiftType.SENIOR_DAY_08_17))) {
            return cur.getEnd().equals(next.getStart());
        }
        if (a == ShiftType.HINTERGRUND_WEEKDAY && b == ShiftType.HINTERGRUND_WEEKEND) {
            return cur.getEnd().equals(next.getStart());
        }
        return false;
    }

    public static List<Violation> auditSchedule(List<Doctor> doctors,
                                                 List<Assignment> assignments,
                                                 Map<String, ShiftSlot> slotById,
                                                 List<Absence> absences,
                                                 PlanningSettings settings) {
        Map<String, List<Assignment>> byDoctor = assignments.stream()
                .collect(Collectors.groupingBy(Assignment::getDoctorId));
        List<Violation> out = new ArrayList<>();
        Map<String, Doctor> docMap = new HashMap<>();
        for (Doctor d : doctors) {
            docMap.put(d.getId(), d);
        }
        for (Map.Entry<String, List<Assignment>> e : byDoctor.entrySet()) {
            String doctorId = e.getKey();
            Doctor doctor = docMap.get(doctorId);
            if (doctor == null) {
                continue;
            }
            List<ShiftSlot> slots = e.getValue().stream()
                    .map(a -> slotById.get(a.getShiftSlotId()))
                    .filter(Objects::nonNull)
                    .sorted((a, b) -> a.getStart().compareTo(b.getStart()))
                    .toList();
            for (int i = 0; i < slots.size(); i++) {
                for (int j = i + 1; j < slots.size(); j++) {
                    if (slots.get(i).overlaps(slots.get(j))) {
                        out.add(new Violation(doctorId, Messages.get("violation.overlap_assigned")));
                    }
                }
            }
            boolean outsidePreferred = false;
            for (Assignment a : e.getValue()) {
                ShiftSlot s = slotById.get(a.getShiftSlotId());
                if (s != null && isAbsentOnSlot(doctor, s, absences)) {
                    out.add(new Violation(doctorId, Messages.get("violation.during_absence")));
                }
                if (s != null && !isSlotOnPreferredDay(doctor, s)) {
                    outsidePreferred = true;
                }
            }
            if (outsidePreferred) {
                out.add(new Violation(doctorId, Messages.get("violation.outside_preferred")));
            }
            if (!doctor.isTrustBasedWorkingTime()) {
                Map<String, Double> hoursPerWeek = new HashMap<>();
                for (ShiftSlot s : slots) {
                    String key = weekKey(s.getStart());
                    hoursPerWeek.merge(key, equivalentHours(s, settings), Double::sum);
                }
                double cap = effectiveWeeklyHourCap(doctor, settings);
                for (Map.Entry<String, Double> we : hoursPerWeek.entrySet()) {
                    if (we.getValue() > cap) {
                        out.add(new Violation(doctorId,
                                Messages.get("violation.week_hours", we.getKey(),
                                        String.format(Locale.ROOT, "%.1f", we.getValue()),
                                        String.format(Locale.ROOT, "%.1f", cap))));
                    }
                }
            }
        }
        addHintergrundWeekSingleDoctorViolations(assignments, slotById, out);
        addResidentPrimaryDepartmentStationCoverageViolations(doctors, assignments, slotById, out);
        addResidentWeKoViolations(doctors, assignments, slotById, out);
        addResidentWeekdayFteViolations(doctors, assignments, slotById, settings, out);
        return out;
    }

    private static void addResidentWeekdayFteViolations(List<Doctor> doctors,
                                                       List<Assignment> assignments,
                                                       Map<String, ShiftSlot> slotById,
                                                       PlanningSettings settings,
                                                       List<Violation> out) {
        LocalDate pMin = slotById.values().stream()
                .map(s -> s.getStart().toLocalDate())
                .min(LocalDate::compareTo)
                .orElse(null);
        LocalDate pMax = slotById.values().stream()
                .map(s -> s.getStart().toLocalDate())
                .max(LocalDate::compareTo)
                .orElse(null);
        if (pMin == null || pMax == null) {
            return;
        }
        Set<LocalDate> publicHolidays = PublicHolidayCalendar.effectivePublicHolidays(settings, pMin, pMax);
        for (Doctor d : doctors) {
            if (d.getRole() != Role.RESIDENT_DOCTOR || !d.isActive()) {
                continue;
            }
            for (LocalDate wkMon : ResidentWeekdayFteTargets.isoWeekMondaysIntersecting(pMin, pMax)) {
                int tgt = ResidentWeekdayFteTargets.weekdayQuotaTarget(d, wkMon, pMin, pMax, assignments, slotById,
                        doctors, publicHolidays);
                if (tgt <= 0) {
                    continue;
                }
                int cur = ResidentWeekdayFteTargets.distinctWeekdayQuotaDaysInWeek(d.getId(), wkMon, pMin, pMax,
                        assignments, slotById, publicHolidays);
                if (cur < tgt) {
                    out.add(new Violation(d.getId(),
                            Messages.get("violation.resident_fte", wkMon, cur, tgt)));
                }
            }
        }
    }

    private static void addResidentWeKoViolations(List<Doctor> doctors,
                                                  List<Assignment> assignments,
                                                  Map<String, ShiftSlot> slotById,
                                                  List<Violation> out) {
        LocalDate pMin = slotById.values().stream()
                .map(s -> s.getStart().toLocalDate())
                .min(LocalDate::compareTo)
                .orElse(null);
        LocalDate pMax = slotById.values().stream()
                .map(s -> s.getStart().toLocalDate())
                .max(LocalDate::compareTo)
                .orElse(null);
        if (pMin == null || pMax == null) {
            return;
        }
        for (Doctor d : doctors) {
            if (d.getRole() != Role.RESIDENT_DOCTOR || !d.isActive()) {
                continue;
            }
            String msg = ResidentWeCompensatoryRules.koInvariantViolation(d, assignments, slotById, doctors, pMin, pMax);
            if (msg != null) {
                out.add(new Violation(d.getId(), msg));
            }
        }
    }

    /**
     * Abteilungen mit mindestens zwei Assistenzärzten (gleiche Hauptabteilung): an jedem Tag mit
     * Stationsdienst-Slot „2“ muss mindestens einer von ihnen diesen Dienst haben.
     */
    private static void addResidentPrimaryDepartmentStationCoverageViolations(List<Doctor> doctors,
                                                                            List<Assignment> assignments,
                                                                            Map<String, ShiftSlot> slotById,
                                                                            List<Violation> out) {
        Set<LocalDate> stationDays = slotById.values().stream()
                .filter(s -> s.getShiftType() == ShiftType.RESIDENT_DEPARTMENT_08_17)
                .map(s -> s.getStart().toLocalDate())
                .collect(Collectors.toSet());
        if (stationDays.isEmpty()) {
            return;
        }
        Map<String, Long> residentsPerDept = doctors.stream()
                .filter(Doctor::isActive)
                .filter(d -> d.getRole() == Role.RESIDENT_DOCTOR)
                .map(Doctor::getEffectivePrimaryDepartmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
        Map<String, Doctor> byId = doctors.stream().collect(Collectors.toMap(Doctor::getId, d -> d, (a, b) -> a));
        for (LocalDate day : stationDays.stream().sorted().toList()) {
            for (Map.Entry<String, Long> e : residentsPerDept.entrySet()) {
                if (e.getValue() < 2) {
                    continue;
                }
                String deptId = e.getKey();
                if (departmentHasResidentStationOnDay(deptId, day, assignments, slotById, byId)) {
                    continue;
                }
                out.add(new Violation("-",
                        Messages.get("violation.dept_station", deptId, day)));
            }
        }
    }

    private static boolean departmentHasResidentStationOnDay(String departmentId, LocalDate day,
                                                             List<Assignment> assignments,
                                                             Map<String, ShiftSlot> slotById,
                                                             Map<String, Doctor> doctorById) {
        for (Assignment a : assignments) {
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null || s.getShiftType() != ShiftType.RESIDENT_DEPARTMENT_08_17) {
                continue;
            }
            if (!s.getStart().toLocalDate().equals(day)) {
                continue;
            }
            Doctor d = doctorById.get(a.getDoctorId());
            if (d == null || !d.isActive() || d.getRole() != Role.RESIDENT_DOCTOR) {
                continue;
            }
            if (departmentId.equals(d.getEffectivePrimaryDepartmentId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * H1/H2 gehören pro Kalenderwoche (Mo–So) einem Arzt; manuelle Zuweisungen dürfen das nicht splitten.
     */
    private static void addHintergrundWeekSingleDoctorViolations(List<Assignment> assignments,
                                                                 Map<String, ShiftSlot> slotById,
                                                                 List<Violation> out) {
        Map<LocalDate, Set<String>> doctorsPerWeek = new HashMap<>();
        for (Assignment a : assignments) {
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null) {
                continue;
            }
            ShiftType t = s.getShiftType();
            if (t != ShiftType.HINTERGRUND_WEEKDAY && t != ShiftType.HINTERGRUND_WEEKEND) {
                continue;
            }
            LocalDate weekStart = s.getStart().toLocalDate().with(DayOfWeek.MONDAY);
            doctorsPerWeek.computeIfAbsent(weekStart, k -> new HashSet<>()).add(a.getDoctorId());
        }
        for (Map.Entry<LocalDate, Set<String>> e : doctorsPerWeek.entrySet()) {
            if (e.getValue().size() > 1) {
                out.add(new Violation("-",
                        Messages.get("violation.hintergrund_split", e.getKey())));
            }
        }
    }

    private static String weekKey(LocalDateTime t) {
        return t.get(IsoFields.WEEK_BASED_YEAR) + "-W" + t.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    private static double equivalentHours(ShiftSlot s, PlanningSettings settings) {
        if (s.getShiftType() == ShiftType.BACKUP_ON_CALL_WEEK) {
            return settings.getBackupEquivalentWeeklyHours();
        }
        return Duration.between(s.getStart(), s.getEnd()).toMinutes() / 60.0;
    }
}

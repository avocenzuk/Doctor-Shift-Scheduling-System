package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.Absence;
import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.FteRules;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.NightShiftPreference;
import com.hospital.shiftscheduling.model.PlanningSettings;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.Schedule;
import com.hospital.shiftscheduling.model.SchedulingConflict;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.i18n.Messages;
import com.hospital.shiftscheduling.validation.ConstraintChecker;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Slot generation, greedy assignment; Nachtschichten in zweiter Phase mit Blöcken (3–4) und
 * Wochentags-Präferenz für {@link Role#NIGHT_DOCTOR}.
 */
public final class SchedulerService {

    /** Gleichmäßige Hintergrund-Rotation: Chefarzt → Leitende → Oberarzt (pro ISO-Woche mit H1/H2). */
    private static final List<Role> HINTERGRUND_ROLE_CYCLE = List.of(
            Role.CHIEF_PHYSICIAN, Role.LEAD_PHYSICIAN, Role.SENIOR_DOCTOR);

    private SchedulerService() {
    }

    /** Stabile Zeilennummer pro Chefarzt/Leitendem für parallele „9“-Slots (cld-{Tag}-{i}). */
    private static Map<String, Integer> chiefLeadPepDaySlotIndexByDoctorId(List<Doctor> doctors) {
        List<Doctor> list = doctors.stream()
                .filter(Doctor::isActive)
                .filter(d -> d.getRole() == Role.CHIEF_PHYSICIAN || d.getRole() == Role.LEAD_PHYSICIAN)
                .filter(d -> d.getEligibleShiftTypes().contains(ShiftType.CHIEF_LEAD_DAY_08_17))
                .sorted(Comparator.comparing(Doctor::getId))
                .toList();
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < list.size(); i++) {
            m.put(list.get(i).getId(), i);
        }
        return m;
    }

    /** Stabile Zeilennummer pro Oberarzt für parallele „1“-Slots (sen-{Tag}-{i}). */
    private static Map<String, Integer> seniorPepDaySlotIndexByDoctorId(List<Doctor> doctors) {
        List<Doctor> list = doctors.stream()
                .filter(Doctor::isActive)
                .filter(d -> d.getRole() == Role.SENIOR_DOCTOR)
                .filter(d -> d.getEligibleShiftTypes().contains(ShiftType.SENIOR_DAY_08_17))
                .sorted(Comparator.comparing(Doctor::getId))
                .toList();
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < list.size(); i++) {
            m.put(list.get(i).getId(), i);
        }
        return m;
    }

    public static SchedulingResult buildSchedule(LocalDate periodStart, LocalDate periodEnd,
                                                 HospitalDataset data) {
        PlanningSettings settings = data.getPlanningSettings();
        List<Doctor> doctors = data.getDoctors().stream()
                .filter(Doctor::isActive)
                .toList();
        Map<String, Integer> chiefLeadSlotIndex = chiefLeadPepDaySlotIndexByDoctorId(doctors);
        Map<String, Integer> seniorSlotIndex = seniorPepDaySlotIndexByDoctorId(doctors);
        int chiefLeadParallel = Math.max(1, chiefLeadSlotIndex.size());
        int seniorParallel = Math.max(1, seniorSlotIndex.size());
        List<ShiftSlot> slots = ShiftSlotGenerator.generateSlots(periodStart, periodEnd, settings,
                chiefLeadParallel, seniorParallel);
        Map<LocalDate, List<ShiftSlot>> hintergrundByWeekMonday = new TreeMap<>();
        List<ShiftSlot> coreSlots = new ArrayList<>();
        for (ShiftSlot s : slots) {
            if (s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY
                    || s.getShiftType() == ShiftType.HINTERGRUND_WEEKEND) {
                LocalDate monday = s.getStart().toLocalDate().with(DayOfWeek.MONDAY);
                hintergrundByWeekMonday.computeIfAbsent(monday, k -> new ArrayList<>()).add(s);
            } else {
                coreSlots.add(s);
            }
        }
        List<ShiftSlot> nonNight = coreSlots.stream()
                .filter(s -> !isNightShift(s.getShiftType()))
                .sorted(Comparator.comparingInt(SchedulerService::difficultyRank)
                        /* Assist.-WE vor anderen „3“-Slots: sonst füllen Mo–Fr den Ko-Tag bevor WE vergeben ist. */
                        .thenComparingInt(s -> s.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19 ? 0 : 1)
                        .thenComparing(ShiftSlot::getStart))
                .toList();
        /* 8W vor Werktags-Nacht „8“: sonst füllen Mo–Fr zuerst die Wochenstunden, und So-8W scheitert
         * oft am FTE-Limit (Sa/So und Mo–So liegen in derselben ISO-Woche). */
        List<ShiftSlot> nightSlots = coreSlots.stream()
                .filter(s -> isNightShift(s.getShiftType()))
                .sorted(Comparator
                        .comparingInt((ShiftSlot s) ->
                                s.getShiftType() == ShiftType.NIGHT_DUTY_WEEKEND_19_07 ? 0 : 1)
                        .thenComparing(ShiftSlot::getStart))
                .toList();
        List<ShiftSlot> ordered = new ArrayList<>(nonNight.size() + nightSlots.size());
        ordered.addAll(nonNight);
        ordered.addAll(nightSlots);

        Map<String, ShiftSlot> slotById = slots.stream()
                .collect(Collectors.toMap(ShiftSlot::getId, s -> s, (a, b) -> a));
        Set<LocalDate> publicHolidays = PublicHolidayCalendar.effectivePublicHolidays(settings, periodStart,
                periodEnd);

        boolean rosterHasNightDoctor = doctors.stream()
                .anyMatch(d -> d.getRole() == Role.NIGHT_DOCTOR);

        List<Assignment> assignments = new ArrayList<>();
        List<SchedulingConflict> conflicts = new ArrayList<>();

        for (ShiftSlot slot : ordered) {
            List<Doctor> eligible = doctors.stream()
                    .filter(d -> ConstraintChecker.isEligible(d, slot))
                    .filter(d -> !ConstraintChecker.isAbsentOnSlot(d, slot, data.getAbsences()))
                    .filter(d -> ConstraintChecker.validateAssignment(d, slot, assignments, slotById,
                            data.getAbsences(), settings, doctors, periodStart, periodEnd) == null)
                    .toList();

            if (eligible.isEmpty()) {
                conflicts.add(new SchedulingConflict(slot.getId(),
                        Messages.get("sched.no_doctor_slot", slot.getId())));
                continue;
            }

            Doctor best;
            if (isNightShift(slot.getShiftType())) {
                eligible = poolForNightSlot(eligible, rosterHasNightDoctor);
                if (eligible.isEmpty()) {
                    conflicts.add(new SchedulingConflict(slot.getId(),
                            Messages.get("sched.no_night_doctor", slot.getId())));
                    continue;
                }
                best = pickNightDoctor(eligible, slot, assignments, slotById);
            } else if (isResidentWeekdayDeptQuotaSlot(slot)) {
                LocalDate wkMon = slot.getStart().toLocalDate().with(DayOfWeek.MONDAY);
                LocalDate day = slot.getStart().toLocalDate();
                Set<String> needyDepts = slot.getShiftType() == ShiftType.RESIDENT_DEPARTMENT_08_17
                        ? residentDepartmentsNeedingStationCoverage(day, doctors, assignments, slotById)
                        : Set.of();
                best = eligible.stream()
                        .min(Comparator
                                /* Zuerst Abteilungs-„2“-Deckung (≥2 Assist.): sonst dominiert FTE-Ausgleich
                                 * und Tage ohne d1-Assist. auf Station bleiben trotz freier Slots. */
                                .comparingInt((Doctor d) -> {
                                    if (slot.getShiftType() != ShiftType.RESIDENT_DEPARTMENT_08_17) {
                                        return 0;
                                    }
                                    String pd = d.getEffectivePrimaryDepartmentId();
                                    return (pd != null && needyDepts.contains(pd)) ? 0 : 1;
                                })
                                .thenComparingInt((Doctor d) -> {
                                    if (d.getRole() != Role.RESIDENT_DOCTOR) {
                                        return 0;
                                    }
                                    int cur = ResidentWeekdayFteTargets.distinctWeekdayQuotaDaysInWeek(d.getId(), wkMon,
                                            periodStart, periodEnd, assignments, slotById, publicHolidays);
                                    int tgt = ResidentWeekdayFteTargets.weekdayQuotaTarget(d, wkMon, periodStart,
                                            periodEnd, assignments, slotById, doctors, publicHolidays);
                                    return cur - tgt;
                                })
                                .thenComparingInt(d -> countAssignments(assignments, d.getId()))
                                .thenComparing(Doctor::getFullName))
                        .orElseThrow();
            } else if (slot.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19) {
                /* Sonst bekommt oft der Assist. mit wenigsten Mo–Fr-Diensten (z. B. 0,6 FTE) alle WE. */
                best = eligible.stream()
                        .min(residentWeekendWeFairnessOrder(assignments, slotById))
                        .orElseThrow();
            } else {
                best = eligible.stream()
                        .min(Comparator
                                .comparingInt((Doctor d) -> countAssignments(assignments, d.getId()))
                                .thenComparing(Doctor::getFullName))
                        .orElseThrow();
            }

            assignments.add(new Assignment(best.getId(), slot.getId()));
        }

        /* Pflicht-„9“/„1“ zuerst festziehen, dann H1/H2 als ein Block pro Kalenderwoche — sonst scheitert
         * assignHintergrundWeekBundle oft und fillUnassigned verteilte H1/H2 auf mehrere Ärzte. */
        enforceChiefLeadNineDays(periodStart, periodEnd, doctors, assignments, slotById,
                data.getAbsences(), settings, conflicts, chiefLeadSlotIndex, publicHolidays);

        enforceSeniorDayOneDays(periodStart, periodEnd, doctors, assignments, slotById,
                data.getAbsences(), settings, conflicts, seniorSlotIndex, publicHolidays);

        int hintergrundWeekIndex = 0;
        for (List<ShiftSlot> weekSlots : hintergrundByWeekMonday.values()) {
            assignHintergrundWeekBundle(weekSlots, doctors, assignments, slotById,
                    data.getAbsences(), settings, conflicts, periodStart, periodEnd,
                    chiefLeadSlotIndex, seniorSlotIndex, hintergrundWeekIndex++);
        }

        ensureMandatoryHintergrundWeeks(hintergrundByWeekMonday, doctors, assignments, slotById,
                data.getAbsences(), settings, conflicts, periodStart, periodEnd,
                chiefLeadSlotIndex, seniorSlotIndex);

        ensureMandatoryResidentWeekendWe(slots, doctors, assignments, slotById,
                data.getAbsences(), settings, conflicts, periodStart, periodEnd);

        ensureMandatoryNightSlots(slots, doctors, assignments, slotById,
                data.getAbsences(), settings, conflicts, rosterHasNightDoctor, periodStart, periodEnd);

        Schedule schedule = new Schedule(periodStart, periodEnd, assignments);
        return new SchedulingResult(schedule, slots, conflicts);
    }

    /**
     * Chefarzt / Leitender: „9“ (08:00–17:00) an jedem Werktag im Zeitraum, der zur Stelle passt —
     * Vollzeit: Mo–Fr alle; Teilzeit: nur an den im Menü gewählten Werktagen.
     */
    private static void enforceChiefLeadNineDays(LocalDate periodStart, LocalDate periodEnd,
                                                 List<Doctor> doctors,
                                                 List<Assignment> assignments,
                                                 Map<String, ShiftSlot> slotById,
                                                 List<Absence> absences,
                                                 PlanningSettings settings,
                                                 List<SchedulingConflict> conflicts,
                                                 Map<String, Integer> pepSlotIndexByDoctorId,
                                                 Set<LocalDate> publicHolidays) {
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            final LocalDate workDay = d;
            DayOfWeek dow = workDay.getDayOfWeek();
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
                continue;
            }
            if (publicHolidays.contains(workDay)) {
                continue;
            }
            List<Doctor> need = doctors.stream()
                    .filter(Doctor::isActive)
                    .filter(doc -> doc.getRole() == Role.CHIEF_PHYSICIAN || doc.getRole() == Role.LEAD_PHYSICIAN)
                    .filter(doc -> doc.getEligibleShiftTypes().contains(ShiftType.CHIEF_LEAD_DAY_08_17))
                    .filter(doc -> chiefLeadNeedsWeekdayNine(doc, workDay))
                    .sorted(Comparator.comparing(Doctor::getId))
                    .toList();
            for (Doctor doc : need) {
                Integer idx = pepSlotIndexByDoctorId.get(doc.getId());
                if (idx == null) {
                    continue;
                }
                ShiftSlot slot = slotById.get("cld-" + workDay + "-" + idx);
                if (slot == null || slot.getShiftType() != ShiftType.CHIEF_LEAD_DAY_08_17) {
                    conflicts.add(new SchedulingConflict("cld-" + workDay + "-" + idx,
                            Messages.get("sched.missing_nine", workDay)));
                    continue;
                }
                if (!ConstraintChecker.isEligible(doc, slot)) {
                    conflicts.add(new SchedulingConflict(slot.getId(),
                            Messages.get("sched.chief_nine_not_eligible", workDay)));
                    continue;
                }
                if (ConstraintChecker.isAbsentOnSlot(doc, slot, absences)) {
                    conflicts.add(new SchedulingConflict(slot.getId(),
                            Messages.get("sched.chief_nine_absent", workDay)));
                    continue;
                }
                List<Assignment> tentative = new ArrayList<>(assignments);
                tentative.removeIf(a -> a.getShiftSlotId().equals(slot.getId()));
                String err = ConstraintChecker.validateAssignment(doc, slot, tentative, slotById, absences, settings,
                        doctors, periodStart, periodEnd);
                if (err != null) {
                    conflicts.add(new SchedulingConflict(slot.getId(),
                            Messages.get("sched.chief_nine_detail", workDay, err)));
                    continue;
                }
                assignments.removeIf(a -> a.getShiftSlotId().equals(slot.getId()));
                assignments.add(new Assignment(doc.getId(), slot.getId()));
            }
        }
    }

    /** Mo–Fr „9“: bei 1,0 FTE immer; bei Teilzeit nur an gewählten Präferenz-Werktagen. */
    private static boolean chiefLeadNeedsWeekdayNine(Doctor doc, LocalDate day) {
        Role r = doc.getRole();
        if (r != Role.CHIEF_PHYSICIAN && r != Role.LEAD_PHYSICIAN) {
            return false;
        }
        DayOfWeek dow = day.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
            return false;
        }
        if (FteRules.isFullTime(doc.getFte())) {
            return true;
        }
        return doc.isPreferredStartDay(dow);
    }

    /**
     * Oberarzt-Stationsdienst „1“ ({@link ShiftType#SENIOR_DAY_08_17}): regulärer Werktag, nicht die
     * Assistenz-Frühdienst-Rotation „1A“ ({@link ShiftType#DAY_DUTY_07_16}).
     */
    private static void enforceSeniorDayOneDays(LocalDate periodStart, LocalDate periodEnd,
                                                List<Doctor> doctors,
                                                List<Assignment> assignments,
                                                Map<String, ShiftSlot> slotById,
                                                List<Absence> absences,
                                                PlanningSettings settings,
                                                List<SchedulingConflict> conflicts,
                                                Map<String, Integer> pepSlotIndexByDoctorId,
                                                Set<LocalDate> publicHolidays) {
        for (LocalDate d = periodStart; !d.isAfter(periodEnd); d = d.plusDays(1)) {
            final LocalDate workDay = d;
            DayOfWeek dow = workDay.getDayOfWeek();
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
                continue;
            }
            if (publicHolidays.contains(workDay)) {
                continue;
            }
            List<Doctor> need = doctors.stream()
                    .filter(Doctor::isActive)
                    .filter(doc -> doc.getRole() == Role.SENIOR_DOCTOR)
                    .filter(doc -> doc.getEligibleShiftTypes().contains(ShiftType.SENIOR_DAY_08_17))
                    .filter(doc -> seniorNeedsWeekdayOne(doc, workDay))
                    .sorted(Comparator.comparing(Doctor::getId))
                    .toList();
            for (Doctor doc : need) {
                Integer idx = pepSlotIndexByDoctorId.get(doc.getId());
                if (idx == null) {
                    continue;
                }
                ShiftSlot slot = slotById.get("sen-" + workDay + "-" + idx);
                if (slot == null || slot.getShiftType() != ShiftType.SENIOR_DAY_08_17) {
                    conflicts.add(new SchedulingConflict("sen-" + workDay + "-" + idx,
                            Messages.get("sched.missing_one", workDay)));
                    continue;
                }
                if (!ConstraintChecker.isEligible(doc, slot)) {
                    conflicts.add(new SchedulingConflict(slot.getId(),
                            Messages.get("sched.senior_one_not_eligible", workDay)));
                    continue;
                }
                if (ConstraintChecker.isAbsentOnSlot(doc, slot, absences)) {
                    conflicts.add(new SchedulingConflict(slot.getId(),
                            Messages.get("sched.senior_one_absent", workDay)));
                    continue;
                }
                List<Assignment> tentative = new ArrayList<>(assignments);
                tentative.removeIf(a -> a.getShiftSlotId().equals(slot.getId()));
                String err = ConstraintChecker.validateAssignment(doc, slot, tentative, slotById, absences, settings,
                        doctors, periodStart, periodEnd);
                if (err != null) {
                    conflicts.add(new SchedulingConflict(slot.getId(),
                            Messages.get("sched.senior_one_detail", workDay, err)));
                    continue;
                }
                assignments.removeIf(a -> a.getShiftSlotId().equals(slot.getId()));
                assignments.add(new Assignment(doc.getId(), slot.getId()));
            }
        }
    }

    /** Mo–Fr „1“ (Oberarzt): bei 1,0 FTE immer; bei Teilzeit nur gewählte Werktage. */
    private static boolean seniorNeedsWeekdayOne(Doctor doc, LocalDate day) {
        if (doc.getRole() != Role.SENIOR_DOCTOR) {
            return false;
        }
        DayOfWeek dow = day.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
            return false;
        }
        if (FteRules.isFullTime(doc.getFte())) {
            return true;
        }
        return doc.isPreferredStartDay(dow);
    }

    /**
     * Ärzte, die den gesamten Hintergrund-Block (PEP-Tage + H1 + H2) einer Kalenderwoche schaffen.
     *
     * @param relaxHintergrund bei true: wöchentliche Stunden- und Werktagswahl lockern (H1+H2-Block)
     * @param relaxConsecutiveHintergrund bei true: keine Sperre zwei Hintergrund-Wochen hintereinander
     */
    private static List<Doctor> doctorsWhoCanTakeFullHintergrundWeek(List<ShiftSlot> weekSlots,
                                                                     List<Doctor> doctors,
                                                                     List<Assignment> assignments,
                                                                     Map<String, ShiftSlot> slotById,
                                                                     List<Absence> absences,
                                                                     PlanningSettings settings,
                                                                     LocalDate periodStart,
                                                                     LocalDate periodEnd,
                                                                     Map<String, Integer> chiefLeadSlotIndex,
                                                                     Map<String, Integer> seniorSlotIndex,
                                                                     boolean relaxHintergrund,
                                                                     boolean relaxConsecutiveHintergrund) {
        LocalDate weekMonday = weekSlots.get(0).getStart().toLocalDate().with(DayOfWeek.MONDAY);
        return doctors.stream()
                .filter(SchedulerService::isChiefLeadOrSeniorForHintergrund)
                .filter(d -> weekSlots.stream().allMatch(slot ->
                        ConstraintChecker.isEligible(d, slot)
                                && !ConstraintChecker.isAbsentOnSlot(d, slot, absences)))
                .filter(d -> {
                    List<ShiftSlot> extended = buildExtendedHintergrundWeek(
                            d, weekMonday, periodStart, periodEnd, weekSlots, slotById,
                            chiefLeadSlotIndex.getOrDefault(d.getId(), 0),
                            seniorSlotIndex.getOrDefault(d.getId(), 0));
                    Set<String> slotIds = extended.stream().map(ShiftSlot::getId).collect(Collectors.toSet());
                    List<Assignment> tentative = new ArrayList<>(assignments);
                    tentative.removeIf(a -> slotIds.contains(a.getShiftSlotId()));
                    for (ShiftSlot slot : extended) {
                        if (!ConstraintChecker.isEligible(d, slot)
                                || ConstraintChecker.isAbsentOnSlot(d, slot, absences)) {
                            return false;
                        }
                        String err = ConstraintChecker.validateAssignment(d, slot, tentative, slotById,
                                absences, settings, false, relaxHintergrund, false,
                                relaxConsecutiveHintergrund, null, null, null);
                        if (err != null) {
                            return false;
                        }
                        tentative.add(new Assignment(d.getId(), slot.getId()));
                    }
                    return true;
                })
                .toList();
    }

    /**
     * Nur H1/H2-Slots der Woche (ohne gleichzeitige Umplanung der Tagschicht „9“/„1“) — letzte Stufe,
     * wenn der Vollpaket-Block für niemanden erfüllbar ist.
     */
    private static List<Doctor> doctorsWhoCanTakeHintergrundH1H2Only(List<ShiftSlot> weekSlots,
                                                                     List<Doctor> doctors,
                                                                     List<Assignment> assignments,
                                                                     Map<String, ShiftSlot> slotById,
                                                                     List<Absence> absences,
                                                                     PlanningSettings settings) {
        List<ShiftSlot> ordered = new ArrayList<>(weekSlots);
        ordered.sort(Comparator.comparing(ShiftSlot::getStart));
        return doctors.stream()
                .filter(SchedulerService::isChiefLeadOrSeniorForHintergrund)
                .filter(d -> ordered.stream().allMatch(slot ->
                        ConstraintChecker.isEligible(d, slot)
                                && !ConstraintChecker.isAbsentOnSlot(d, slot, absences)))
                .filter(d -> {
                    Set<String> slotIds = ordered.stream().map(ShiftSlot::getId).collect(Collectors.toSet());
                    List<Assignment> tentative = new ArrayList<>(assignments);
                    tentative.removeIf(a -> slotIds.contains(a.getShiftSlotId()));
                    for (ShiftSlot slot : ordered) {
                        String err = ConstraintChecker.validateAssignment(d, slot, tentative, slotById,
                                absences, settings, false, true, false, false, null, null, null);
                        if (err != null) {
                            return false;
                        }
                        tentative.add(new Assignment(d.getId(), slot.getId()));
                    }
                    return true;
                })
                .toList();
    }

    private static boolean isChiefLeadOrSeniorForHintergrund(Doctor d) {
        Role r = d.getRole();
        return r == Role.CHIEF_PHYSICIAN || r == Role.LEAD_PHYSICIAN || r == Role.SENIOR_DOCTOR;
    }

    /**
     * Jede Kalenderwoche mit H1/H2 soll besetzt sein. Zwei aufeinanderfolgende Hintergrund-Wochen pro Arzt
     * werden nicht gelockert. Bei fehlenden Kandidaten für den Vollpaket-Block: nur H1/H2 (ohne PEP-Umplanung);
     * wenn auch das unmöglich ist: Konflikt (Woche bleibt offen).
     */
    private static void ensureMandatoryHintergrundWeeks(Map<LocalDate, List<ShiftSlot>> hintergrundByWeekMonday,
                                                        List<Doctor> doctors,
                                                        List<Assignment> assignments,
                                                        Map<String, ShiftSlot> slotById,
                                                        List<Absence> absences,
                                                        PlanningSettings settings,
                                                        List<SchedulingConflict> conflicts,
                                                        LocalDate periodStart,
                                                        LocalDate periodEnd,
                                                        Map<String, Integer> chiefLeadSlotIndex,
                                                        Map<String, Integer> seniorSlotIndex) {
        List<Map.Entry<LocalDate, List<ShiftSlot>>> hintergrundWeeks =
                new ArrayList<>(hintergrundByWeekMonday.entrySet());
        for (int wi = 0; wi < hintergrundWeeks.size(); wi++) {
            Map.Entry<LocalDate, List<ShiftSlot>> e = hintergrundWeeks.get(wi);
            List<ShiftSlot> weekSlots = e.getValue();
            if (weekSlots == null || weekSlots.isEmpty()) {
                continue;
            }
            weekSlots.sort(Comparator.comparing(ShiftSlot::getStart));
            Set<String> weekSlotIds = weekSlots.stream().map(ShiftSlot::getId).collect(Collectors.toSet());
            boolean allAssigned = weekSlots.stream()
                    .allMatch(slot -> assignments.stream().anyMatch(a -> a.getShiftSlotId().equals(slot.getId())));
            Set<String> doctorIds = assignments.stream()
                    .filter(a -> weekSlotIds.contains(a.getShiftSlotId()))
                    .map(Assignment::getDoctorId)
                    .collect(Collectors.toSet());
            boolean oneDoctorCoversWeek = doctorIds.size() <= 1;
            if (allAssigned && oneDoctorCoversWeek && !doctorIds.isEmpty()) {
                continue;
            }
            assignments.removeIf(a -> weekSlotIds.contains(a.getShiftSlotId()));
            LocalDate weekMonday = e.getKey();
            List<Doctor> canTakeAll = doctorsWhoCanTakeFullHintergrundWeek(weekSlots, doctors, assignments,
                    slotById, absences, settings, periodStart, periodEnd, chiefLeadSlotIndex, seniorSlotIndex,
                    true, false);
            boolean h1H2Only = false;
            if (canTakeAll.isEmpty()) {
                canTakeAll = doctorsWhoCanTakeHintergrundH1H2Only(weekSlots, doctors, assignments,
                        slotById, absences, settings);
                h1H2Only = !canTakeAll.isEmpty();
            }
            if (canTakeAll.isEmpty()) {
                conflicts.add(new SchedulingConflict(weekSlots.get(0).getId(),
                        Messages.get("sched.hintergrund_none", weekMonday)));
                continue;
            }
            if (h1H2Only) {
                conflicts.add(new SchedulingConflict(weekSlots.get(0).getId(),
                        Messages.get("sched.hintergrund_h1h2_only", weekMonday)));
            }
            Doctor best = pickDoctorForHintergrundWeekRotation(canTakeAll, doctors, assignments, slotById,
                    periodStart, periodEnd, wi);
            if (h1H2Only) {
                assignments.removeIf(a -> weekSlotIds.contains(a.getShiftSlotId()));
                for (ShiftSlot slot : weekSlots) {
                    assignments.add(new Assignment(best.getId(), slot.getId()));
                }
            } else {
                List<ShiftSlot> extended = buildExtendedHintergrundWeek(
                        best, e.getKey(), periodStart, periodEnd, weekSlots, slotById,
                        chiefLeadSlotIndex.getOrDefault(best.getId(), 0),
                        seniorSlotIndex.getOrDefault(best.getId(), 0));
                Set<String> extendedIds = extended.stream().map(ShiftSlot::getId).collect(Collectors.toSet());
                assignments.removeIf(a -> extendedIds.contains(a.getShiftSlotId()));
                for (ShiftSlot slot : extended) {
                    assignments.add(new Assignment(best.getId(), slot.getId()));
                }
            }
        }
    }

    /** Letzter ISO-Montag einer Hintergrund-Woche dieses Arztes im Zeitraum, sonst null (noch keine im Plan). */
    private static LocalDate lastHintergrundWeekMondayInPeriod(String doctorId,
                                                               List<Assignment> assignments,
                                                               Map<String, ShiftSlot> slotById,
                                                               LocalDate periodStart,
                                                               LocalDate periodEnd) {
        LocalDate best = null;
        for (Assignment a : assignments) {
            if (!a.getDoctorId().equals(doctorId)) {
                continue;
            }
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null) {
                continue;
            }
            if (s.getShiftType() != ShiftType.HINTERGRUND_WEEKDAY
                    && s.getShiftType() != ShiftType.HINTERGRUND_WEEKEND) {
                continue;
            }
            LocalDate mon = s.getStart().toLocalDate().with(DayOfWeek.MONDAY);
            if (mon.isBefore(periodStart) || mon.isAfter(periodEnd)) {
                continue;
            }
            if (best == null || mon.isAfter(best)) {
                best = mon;
            }
        }
        return best;
    }

    /**
     * Hintergrund-Woche: faire Last je Arzt, dann <strong>Ausgleich zwischen Rollen</strong> (Summe H-Wochen
     * je Rolle Chefarzt / Leitende / Oberarzt), dann Zyklus {@link #HINTERGRUND_ROLE_CYCLE} und Rotation
     * bei mehreren Ärzten derselben Rolle.
     */
    private static Doctor pickDoctorForHintergrundWeekRotation(List<Doctor> candidates,
                                                                 List<Doctor> fullRoster,
                                                                 List<Assignment> assignments,
                                                                 Map<String, ShiftSlot> slotById,
                                                                 LocalDate periodStart,
                                                                 LocalDate periodEnd,
                                                                 int chronologicalWeekIndexInPeriod) {
        long minH = candidates.stream()
                .mapToLong(d -> countHintergrundCalendarWeeks(assignments, d.getId(), slotById))
                .min()
                .orElse(0);
        List<Doctor> withMin = candidates.stream()
                .filter(d -> countHintergrundCalendarWeeks(assignments, d.getId(), slotById) == minH)
                .toList();
        List<Doctor> withZeroInPeriod = withMin.stream()
                .filter(d -> countHintergrundCalendarWeeks(assignments, d.getId(), slotById) == 0)
                .toList();
        List<Doctor> tied = !withZeroInPeriod.isEmpty() ? new ArrayList<>(withZeroInPeriod) : new ArrayList<>(withMin);
        if (tied.isEmpty()) {
            return candidates.get(0);
        }
        Set<Role> rolesInTied = tied.stream().map(Doctor::getRole).collect(Collectors.toSet());
        long minRoleSum = rolesInTied.stream()
                .mapToLong(r -> hintergrundWeekSumForRole(r, fullRoster, assignments, slotById))
                .min()
                .orElse(0L);
        List<Doctor> balanced = tied.stream()
                .filter(d -> hintergrundWeekSumForRole(d.getRole(), fullRoster, assignments, slotById) == minRoleSum)
                .toList();
        if (balanced.isEmpty()) {
            balanced = tied;
        }
        List<Doctor> sorted = new ArrayList<>(balanced);
        sorted.sort(Comparator
                .comparing((Doctor d) -> lastHintergrundWeekMondayInPeriod(d.getId(), assignments, slotById,
                        periodStart, periodEnd), Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(Doctor::getId));
        for (int offset = 0; offset < HINTERGRUND_ROLE_CYCLE.size(); offset++) {
            Role preferred = HINTERGRUND_ROLE_CYCLE.get(
                    Math.floorMod(chronologicalWeekIndexInPeriod + offset, HINTERGRUND_ROLE_CYCLE.size()));
            List<Doctor> inRole = sorted.stream()
                    .filter(d -> d.getRole() == preferred)
                    .toList();
            if (inRole.isEmpty()) {
                continue;
            }
            if (inRole.size() == 1) {
                return inRole.get(0);
            }
            int roleIdx = HINTERGRUND_ROLE_CYCLE.indexOf(preferred);
            int ordinal = hintergrundRolePhaseOrdinal(roleIdx, chronologicalWeekIndexInPeriod);
            return inRole.get(Math.floorMod(ordinal, inRole.size()));
        }
        return sorted.get(Math.floorMod(chronologicalWeekIndexInPeriod, sorted.size()));
    }

    /** Summe der Hintergrund-Kalenderwochen aller aktiven Ärzte dieser Rolle (Chef/Leitende/Oberarzt). */
    private static long hintergrundWeekSumForRole(Role role, List<Doctor> fullRoster,
                                                  List<Assignment> assignments,
                                                  Map<String, ShiftSlot> slotById) {
        return fullRoster.stream()
                .filter(Doctor::isActive)
                .filter(d -> d.getRole() == role)
                .filter(SchedulerService::isChiefLeadOrSeniorForHintergrund)
                .mapToLong(d -> countHintergrundCalendarWeeks(assignments, d.getId(), slotById))
                .sum();
    }

    /**
     * Wie oft diese Rolle schon „dran“ war (Kalenderwochen 0 … weekIndex-1 im gleichen 3er-Zyklus).
     */
    private static int hintergrundRolePhaseOrdinal(int roleIndexInCycle, int chronologicalWeekIndexInPeriod) {
        int c = 0;
        for (int i = 0; i < chronologicalWeekIndexInPeriod; i++) {
            if (i % HINTERGRUND_ROLE_CYCLE.size() == roleIndexInCycle) {
                c++;
            }
        }
        return c;
    }

    /**
     * Hintergrund (H1 Mo–Fr, H2 WE): ein Arzt übernimmt alle H1- und H2-Slots derselben Kalenderwoche
     * (Mo–So), sofern im Planungszeitraum vorhanden. Für Chefarzt/Leitenden („9“) bzw. Oberarzt („1“)
     * werden die Werktags-Tagschichten Mo–Fr im selben Block mitgeplant (08:00–17:00).
     */
    private static void assignHintergrundWeekBundle(List<ShiftSlot> weekSlots, List<Doctor> doctors,
                                                    List<Assignment> assignments,
                                                    Map<String, ShiftSlot> slotById,
                                                    List<Absence> absences,
                                                    PlanningSettings settings,
                                                    List<SchedulingConflict> conflicts,
                                                    LocalDate periodStart, LocalDate periodEnd,
                                                    Map<String, Integer> chiefLeadSlotIndex,
                                                    Map<String, Integer> seniorSlotIndex,
                                                    int chronologicalWeekIndexInPeriod) {
        if (weekSlots == null || weekSlots.isEmpty()) {
            return;
        }
        weekSlots.sort(Comparator.comparing(ShiftSlot::getStart));
        LocalDate weekMonday = weekSlots.get(0).getStart().toLocalDate().with(DayOfWeek.MONDAY);

        List<Doctor> canTakeAll = doctorsWhoCanTakeFullHintergrundWeek(weekSlots, doctors, assignments,
                slotById, absences, settings, periodStart, periodEnd, chiefLeadSlotIndex, seniorSlotIndex,
                false, false);
        if (canTakeAll.isEmpty() && settings.isMandatoryHintergrundBundleRelaxConstraints()) {
            canTakeAll = doctorsWhoCanTakeFullHintergrundWeek(weekSlots, doctors, assignments,
                    slotById, absences, settings, periodStart, periodEnd, chiefLeadSlotIndex, seniorSlotIndex,
                    true, false);
        }
        if (canTakeAll.isEmpty()) {
            /* Pflichtbesetzung erfolgt in ensureMandatoryHintergrundWeeks (inkl. Lockerungen). */
            return;
        }
        Doctor best = pickDoctorForHintergrundWeekRotation(canTakeAll, doctors, assignments, slotById,
                periodStart, periodEnd, chronologicalWeekIndexInPeriod);
        List<ShiftSlot> extended = buildExtendedHintergrundWeek(
                best, weekMonday, periodStart, periodEnd, weekSlots, slotById,
                chiefLeadSlotIndex.getOrDefault(best.getId(), 0),
                seniorSlotIndex.getOrDefault(best.getId(), 0));
        Set<String> slotIds = extended.stream().map(ShiftSlot::getId).collect(Collectors.toSet());
        assignments.removeIf(a -> slotIds.contains(a.getShiftSlotId()));
        for (ShiftSlot slot : extended) {
            assignments.add(new Assignment(best.getId(), slot.getId()));
        }
    }

    /**
     * Pflicht: je Kalendertag Sa/So genau ein Assist.-WE — nach allen Enforce-Schritten, mit optional
     * gelockerten Stunden-/Ruhe-Regeln ({@link PlanningSettings#isMandatoryResidentWeekendWeRelaxConstraints()}).
     */
    private static void ensureMandatoryResidentWeekendWe(List<ShiftSlot> slots,
                                                         List<Doctor> doctors,
                                                         List<Assignment> assignments,
                                                         Map<String, ShiftSlot> slotById,
                                                         List<Absence> absences,
                                                         PlanningSettings settings,
                                                         List<SchedulingConflict> conflicts,
                                                         LocalDate periodStart,
                                                         LocalDate periodEnd) {
        boolean relax = settings.isMandatoryResidentWeekendWeRelaxConstraints();
        List<ShiftSlot> weSlots = slots.stream()
                .filter(s -> s.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19)
                .sorted(Comparator.comparing(ShiftSlot::getStart))
                .toList();
        for (ShiftSlot slot : weSlots) {
            if (assignments.stream().anyMatch(a -> a.getShiftSlotId().equals(slot.getId()))) {
                continue;
            }
            List<Doctor> eligible = doctors.stream()
                    .filter(Doctor::isActive)
                    .filter(d -> ConstraintChecker.isEligible(d, slot))
                    .filter(d -> !ConstraintChecker.isAbsentOnSlot(d, slot, absences))
                    .filter(d -> ConstraintChecker.validateAssignment(d, slot, assignments, slotById,
                            absences, settings, relax, false, false, false, doctors, periodStart, periodEnd) == null)
                    .sorted(residentWeekendWeFairnessOrder(assignments, slotById))
                    .toList();
            if (eligible.isEmpty()) {
                conflicts.add(new SchedulingConflict(slot.getId(),
                        Messages.get("sched.mandatory_we", slot.getId())));
                continue;
            }
            assignments.add(new Assignment(eligible.get(0).getId(), slot.getId()));
        }
    }

    private static long countResidentWeekendWeAssignments(List<Assignment> assignments, String doctorId,
                                                          Map<String, ShiftSlot> slotById) {
        return assignments.stream()
                .filter(a -> a.getDoctorId().equals(doctorId))
                .map(a -> slotById.get(a.getShiftSlotId()))
                .filter(Objects::nonNull)
                .filter(s -> s.getShiftType() == ShiftType.RESIDENT_WEEKEND_07_19)
                .count();
    }

    /**
     * Assist.-WE möglichst gleichmäßig: zuerst wenigste bisherige WE, dann wenigste Gesamtzuweisungen.
     */
    private static Comparator<Doctor> residentWeekendWeFairnessOrder(List<Assignment> assignments,
                                                                     Map<String, ShiftSlot> slotById) {
        return Comparator
                .comparingLong((Doctor d) -> countResidentWeekendWeAssignments(assignments, d.getId(), slotById))
                .thenComparingInt((Doctor d) -> countAssignments(assignments, d.getId()))
                .thenComparing(Doctor::getFullName);
    }

    private static String isoWeekKey(ShiftSlot s) {
        LocalDate d = s.getStart().toLocalDate();
        return d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /** 0 = 8W; 1 = Freitag „8“; 2 = Mo–Do „8“. */
    private static int nightDutyOrderWithinIsoWeek(ShiftSlot s) {
        if (s.getShiftType() == ShiftType.NIGHT_DUTY_WEEKEND_19_07) {
            return 0;
        }
        if (s.getShiftType() == ShiftType.NIGHT_DUTY_19_07
                && s.getStart().getDayOfWeek() == DayOfWeek.FRIDAY) {
            return 1;
        }
        return 2;
    }

    /**
     * Pflicht: jeder Nacht-Slot (8/8W) besetzt — Nachtärzte zuerst, sonst Assistenz. Bei
     * {@link PlanningSettings#isMandatoryWeekend8wRelaxConstraints()} Ruhe/Wochenstunden für Nachbesetzung lockern.
     */
    private static void ensureMandatoryNightSlots(List<ShiftSlot> slots, List<Doctor> doctors,
                                                  List<Assignment> assignments,
                                                  Map<String, ShiftSlot> slotById,
                                                  List<Absence> absences,
                                                  PlanningSettings settings,
                                                  List<SchedulingConflict> conflicts,
                                                  boolean rosterHasNightDoctor,
                                                  LocalDate periodStart,
                                                  LocalDate periodEnd) {
        boolean relax = settings.isMandatoryWeekend8wRelaxConstraints();
        List<ShiftSlot> nightList = slots.stream()
                .filter(s -> isNightShift(s.getShiftType()))
                .sorted(Comparator.comparing(ShiftSlot::getStart))
                .toList();
        for (ShiftSlot slot : nightList) {
            if (assignments.stream().anyMatch(a -> a.getShiftSlotId().equals(slot.getId()))) {
                continue;
            }
            List<Doctor> eligible = doctors.stream()
                    .filter(Doctor::isActive)
                    .filter(d -> ConstraintChecker.isEligible(d, slot))
                    .filter(d -> !ConstraintChecker.isAbsentOnSlot(d, slot, absences))
                    .filter(d -> ConstraintChecker.validateAssignment(d, slot, assignments, slotById,
                            absences, settings, false, false, relax, false, doctors, periodStart, periodEnd) == null)
                    .toList();
            if (eligible.isEmpty()) {
                conflicts.add(new SchedulingConflict(slot.getId(),
                        Messages.get("sched.mandatory_night", slot.getId())));
                continue;
            }
            eligible = poolForNightSlot(eligible, rosterHasNightDoctor);
            if (eligible.isEmpty()) {
                conflicts.add(new SchedulingConflict(slot.getId(),
                        Messages.get("sched.no_night_doctor", slot.getId())));
                continue;
            }
            Doctor best = pickNightDoctor(eligible, slot, assignments, slotById);
            assignments.add(new Assignment(best.getId(), slot.getId()));
        }
    }

    /**
     * Mo–Fr „9“ (cld-*-i) bzw. „1“ (sen-*-i) pro Arztzeile, plus alle H1/H2 der Kalenderwoche.
     * Vollzeit: alle Werktage mit PEP. Teilzeit: nur Tage mit Stations-/Chefdienst ({@link #chiefLeadNeedsWeekdayNine},
     * {@link #seniorNeedsWeekdayOne}) — an übrigen Werktagen nur H1 (kein „1/9“ im Block), ohne andere Oberarzt-Zeilen.
     */
    private static List<ShiftSlot> buildExtendedHintergrundWeek(Doctor doc, LocalDate weekMonday,
                                                                LocalDate periodStart, LocalDate periodEnd,
                                                                List<ShiftSlot> h1h2Slots,
                                                                Map<String, ShiftSlot> slotById,
                                                                int pepDayIndexChiefLead,
                                                                int pepDayIndexSenior) {
        Role role = doc.getRole();
        boolean fullTime = FteRules.isFullTime(doc.getFte());
        List<ShiftSlot> daySlots = new ArrayList<>();
        if (role == Role.CHIEF_PHYSICIAN || role == Role.LEAD_PHYSICIAN) {
            for (int i = 0; i < 5; i++) {
                LocalDate d = weekMonday.plusDays(i);
                if (d.isBefore(periodStart) || d.isAfter(periodEnd)) {
                    continue;
                }
                if (!fullTime && !chiefLeadNeedsWeekdayNine(doc, d)) {
                    continue;
                }
                ShiftSlot s = slotById.get("cld-" + d + "-" + pepDayIndexChiefLead);
                if (s != null) {
                    daySlots.add(s);
                }
            }
        } else if (role == Role.SENIOR_DOCTOR) {
            for (int i = 0; i < 5; i++) {
                LocalDate d = weekMonday.plusDays(i);
                if (d.isBefore(periodStart) || d.isAfter(periodEnd)) {
                    continue;
                }
                if (!fullTime && !seniorNeedsWeekdayOne(doc, d)) {
                    continue;
                }
                ShiftSlot s = slotById.get("sen-" + d + "-" + pepDayIndexSenior);
                if (s != null) {
                    daySlots.add(s);
                }
            }
        }
        List<ShiftSlot> all = new ArrayList<>(daySlots.size() + h1h2Slots.size());
        all.addAll(daySlots);
        all.addAll(h1h2Slots);
        all.sort(Comparator.comparing(ShiftSlot::getStart));
        return all;
    }

    private static Doctor pickNightDoctor(List<Doctor> pool, ShiftSlot slot,
                                          List<Assignment> assignments,
                                          Map<String, ShiftSlot> slotById) {
        LocalDate nightStart = slot.getStart().toLocalDate();
        return pool.stream()
                .max(Comparator
                        .comparingInt((Doctor d) -> nightScore(d, nightStart, assignments, slotById))
                        .thenComparing(Doctor::getFullName))
                .orElseThrow();
    }

    private static int nightScore(Doctor d, LocalDate nightStart, List<Assignment> assignments,
                                  Map<String, ShiftSlot> slotById) {
        int score = 0;
        NightShiftPreference pref = d.getNightShiftPreference();
        if (pref == NightShiftPreference.WEEKEND_FRI_SUN && isWeekendNightPreferenceDay(nightStart)) {
            score += 400;
        }
        if (pref == NightShiftPreference.WEEKDAY_MON_THU && isWeekdayNightPreferenceDay(nightStart)) {
            score += 400;
        }
        int streakBefore = consecutiveNightsEndingBefore(d.getId(), nightStart, assignments, slotById);
        if (streakBefore >= 1 && streakBefore < 4) {
            score += 280;
        }
        if (streakBefore >= 4) {
            score -= 10_000;
        }
        if (streakBefore == 0) {
            if (pref == NightShiftPreference.WEEKEND_FRI_SUN && isWeekendNightPreferenceDay(nightStart)) {
                score += 80;
            }
            if (pref == NightShiftPreference.WEEKDAY_MON_THU && isWeekdayNightPreferenceDay(nightStart)) {
                score += 80;
            }
        }
        score -= countAssignments(assignments, d.getId()) * 3;
        return score;
    }

    private static boolean isWeekendNightPreferenceDay(LocalDate d) {
        DayOfWeek dow = d.getDayOfWeek();
        return dow == DayOfWeek.FRIDAY || dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }

    private static boolean isWeekdayNightPreferenceDay(LocalDate d) {
        DayOfWeek dow = d.getDayOfWeek();
        return dow == DayOfWeek.MONDAY || dow == DayOfWeek.TUESDAY
                || dow == DayOfWeek.WEDNESDAY || dow == DayOfWeek.THURSDAY;
    }

    private static boolean hasNightAssignmentOnDate(String doctorId, LocalDate nightStartDay,
                                                      List<Assignment> assignments,
                                                      Map<String, ShiftSlot> slotById) {
        for (Assignment a : assignments) {
            if (!a.getDoctorId().equals(doctorId)) {
                continue;
            }
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null || !isNightShift(s.getShiftType())) {
                continue;
            }
            if (s.getStart().toLocalDate().equals(nightStartDay)) {
                return true;
            }
        }
        return false;
    }

    private static int consecutiveNightsEndingBefore(String doctorId, LocalDate upcomingNightStart,
                                                     List<Assignment> assignments,
                                                     Map<String, ShiftSlot> slotById) {
        int streak = 0;
        LocalDate d = upcomingNightStart.minusDays(1);
        while (hasNightAssignmentOnDate(doctorId, d, assignments, slotById)) {
            streak++;
            d = d.minusDays(1);
        }
        return streak;
    }

    private static boolean isNightShift(ShiftType t) {
        return t == ShiftType.NIGHT_DUTY_19_07 || t == ShiftType.NIGHT_DUTY_WEEKEND_19_07;
    }

    /**
     * Nacht: zuerst nur {@link Role#NIGHT_DOCTOR} (PEP „8“ / „8W“). Nur wenn keiner verfügbar ist,
     * springen Assistenzärzte ein (letzte Option). Gibt es im Kader keinen Nachtarzt, übernehmen
     * Assistenzärzte die Nacht direkt.
     */
    private static List<Doctor> poolForNightSlot(List<Doctor> eligible, boolean rosterHasNightDoctor) {
        List<Doctor> nightOber = eligible.stream()
                .filter(d -> d.getRole() == Role.NIGHT_DOCTOR)
                .toList();
        if (!nightOber.isEmpty()) {
            return nightOber;
        }
        List<Doctor> residents = eligible.stream()
                .filter(d -> d.getRole() == Role.RESIDENT_DOCTOR)
                .toList();
        if (!rosterHasNightDoctor) {
            return residents;
        }
        if (!residents.isEmpty()) {
            return residents;
        }
        return eligible;
    }

    /**
     * Abteilungen mit ≥2 Assistenzärzten (Hauptabteilung), an diesem Tag noch ohne besetzten Stationsdienst „2“.
     */
    private static Set<String> residentDepartmentsNeedingStationCoverage(LocalDate day,
                                                                         List<Doctor> doctors,
                                                                         List<Assignment> assignments,
                                                                         Map<String, ShiftSlot> slotById) {
        Map<String, Long> countByDept = doctors.stream()
                .filter(Doctor::isActive)
                .filter(d -> d.getRole() == Role.RESIDENT_DOCTOR)
                .map(Doctor::getEffectivePrimaryDepartmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
        Map<String, Doctor> doctorById = doctors.stream()
                .collect(Collectors.toMap(Doctor::getId, d -> d, (a, b) -> a));
        Set<String> needy = new HashSet<>();
        for (Map.Entry<String, Long> e : countByDept.entrySet()) {
            if (e.getValue() < 2) {
                continue;
            }
            if (!departmentHasAssistenzStationOnDay(e.getKey(), day, assignments, slotById, doctorById)) {
                needy.add(e.getKey());
            }
        }
        return needy;
    }

    private static boolean departmentHasAssistenzStationOnDay(String departmentId, LocalDate day,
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

    private static boolean isResidentWeekdayDeptQuotaSlot(ShiftSlot slot) {
        LocalDate d = slot.getStart().toLocalDate();
        DayOfWeek w = d.getDayOfWeek();
        if (w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY) {
            return false;
        }
        return ResidentWeekdayFteTargets.countsTowardWeekdayDeptQuota(slot.getShiftType());
    }

    private static int difficultyRank(ShiftSlot s) {
        return switch (s.getShiftType()) {
            case BACKUP_ON_CALL_WEEK, HINTERGRUND_WEEKDAY, HINTERGRUND_WEEKEND -> 0;
            case NIGHT_DUTY_19_07, NIGHT_DUTY_WEEKEND_19_07 -> 1;
            case LATE_DUTY_10_30_19, LATE_DUTY_WEEKEND_10_30_19 -> 2;
            case DAY_DUTY_07_16, DAY_DUTY_WEEKEND_07_16, CHIEF_LEAD_DAY_08_17, SENIOR_DAY_08_17,
                    RESIDENT_DEPARTMENT_08_17, RESIDENT_WEEKEND_07_19 -> 3;
        };
    }

    private static int countAssignments(List<Assignment> list, String doctorId) {
        int n = 0;
        for (Assignment a : list) {
            if (a.getDoctorId().equals(doctorId)) {
                n++;
            }
        }
        return n;
    }

    /**
     * Anzahl der Kalenderwochen (ISO-Montag), in denen der Arzt bereits H1/H2 hat — für faire Rotation.
     */
    private static long countHintergrundCalendarWeeks(List<Assignment> assignments, String doctorId,
                                                      Map<String, ShiftSlot> slotById) {
        return assignments.stream()
                .filter(a -> a.getDoctorId().equals(doctorId))
                .map(a -> slotById.get(a.getShiftSlotId()))
                .filter(Objects::nonNull)
                .filter(s -> s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY
                        || s.getShiftType() == ShiftType.HINTERGRUND_WEEKEND)
                .map(s -> s.getStart().toLocalDate().with(DayOfWeek.MONDAY))
                .distinct()
                .count();
    }

    /**
     * Result of one scheduler run.
     */
    public static final class SchedulingResult {
        private final Schedule schedule;
        private final List<ShiftSlot> slots;
        private final List<SchedulingConflict> conflicts;

        public SchedulingResult(Schedule schedule, List<ShiftSlot> slots,
                                List<SchedulingConflict> conflicts) {
            this.schedule = schedule;
            this.slots = slots;
            this.conflicts = conflicts;
        }

        public Schedule getSchedule() {
            return schedule;
        }

        public List<ShiftSlot> getSlots() {
            return slots;
        }

        public List<SchedulingConflict> getConflicts() {
            return conflicts;
        }

        public Map<String, ShiftSlot> slotById() {
            Map<String, ShiftSlot> m = new HashMap<>();
            for (ShiftSlot s : slots) {
                m.put(s.getId(), s);
            }
            return m;
        }
    }
}

package com.hospital.shiftscheduling.report;

import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.PlanningSnapshot;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.model.Violation;
import com.hospital.shiftscheduling.i18n.Messages;
import com.hospital.shiftscheduling.rules.ResidentWeCompensatoryRules;
import com.hospital.shiftscheduling.validation.ConstraintChecker;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Text reports: schedule overview, per-doctor statistics, violations.
 */
public final class ReportService {

    /** @see ResidentWeCompensatoryRules#COMPENSATORY_DAY_LABEL */
    public static final String COMPENSATORY_DAY_LABEL = ResidentWeCompensatoryRules.COMPENSATORY_DAY_LABEL;

    private ReportService() {
    }

    public static String formatScheduleOverview(PlanningSnapshot snapshot, List<Doctor> doctors) {
        if (snapshot == null || snapshot.getSchedule() == null) {
            return Messages.get("report.no_schedule");
        }
        Map<String, String> names = doctors.stream()
                .collect(Collectors.toMap(Doctor::getId, Doctor::getFullName, (a, b) -> a));
        Map<String, ShiftSlot> byId = snapshot.getSlots().stream()
                .collect(Collectors.toMap(ShiftSlot::getId, s -> s, (a, b) -> a));

        StringBuilder sb = new StringBuilder();
        sb.append(Messages.get("report.period",
                        snapshot.getSchedule().getPeriodStart(),
                        snapshot.getSchedule().getPeriodEnd()))
                .append(System.lineSeparator());
        sb.append(Messages.get("report.assignments", snapshot.getSchedule().getAssignments().size()))
                .append(System.lineSeparator());
        snapshot.getSchedule().getAssignments().stream()
                .sorted(Comparator.comparing(a -> byId.get(a.getShiftSlotId()).getStart()))
                .forEach(a -> {
                    ShiftSlot s = byId.get(a.getShiftSlotId());
                    sb.append(String.format(Locale.ROOT, "  %-12s  %-28s  %s — %s%n",
                            s.getShiftType(),
                            names.getOrDefault(a.getDoctorId(), a.getDoctorId()),
                            s.getStart(),
                            s.getEnd()));
                });
        if (!snapshot.getConflicts().isEmpty()) {
            sb.append(System.lineSeparator()).append(Messages.get("report.conflicts_header"))
                    .append(System.lineSeparator());
            snapshot.getConflicts().forEach(c ->
                    sb.append("  ").append(c.getShiftSlotId()).append(": ").append(c.getMessage())
                            .append(System.lineSeparator()));
        }
        return sb.toString();
    }

    public static String formatDoctorStatistics(PlanningSnapshot snapshot, List<Doctor> doctors) {
        if (snapshot == null || snapshot.getSchedule() == null) {
            return "";
        }
        Map<String, Long> counts = new HashMap<>();
        for (Assignment a : snapshot.getSchedule().getAssignments()) {
            counts.merge(a.getDoctorId(), 1L, Long::sum);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(Messages.get("report.stats_header")).append(System.lineSeparator());
        doctors.stream()
                .sorted(Comparator.comparing(Doctor::getRole).thenComparing(Doctor::getFullName))
                .forEach(d -> sb.append(String.format(Locale.ROOT, "  %-30s  %d%n",
                        d.getFullName(), counts.getOrDefault(d.getId(), 0L))));
        return sb.toString();
    }

    public static String formatViolations(PlanningSnapshot snapshot, List<Doctor> doctors,
                                          List<com.hospital.shiftscheduling.model.Absence> absences,
                                          com.hospital.shiftscheduling.model.PlanningSettings settings) {
        if (snapshot == null || snapshot.getSchedule() == null) {
            return "";
        }
        Map<String, ShiftSlot> slotById = snapshot.getSlots().stream()
                .collect(Collectors.toMap(ShiftSlot::getId, s -> s, (a, b) -> a));
        List<Violation> v = ConstraintChecker.auditSchedule(doctors,
                snapshot.getSchedule().getAssignments(), slotById, absences, settings);
        if (v.isEmpty()) {
            return Messages.get("report.violations_none") + System.lineSeparator();
        }
        StringBuilder sb = new StringBuilder();
        sb.append(Messages.get("report.violations_header")).append(System.lineSeparator());
        Map<String, String> names = doctors.stream()
                .collect(Collectors.toMap(Doctor::getId, Doctor::getFullName, (a, b) -> a));
        for (Violation x : v) {
            sb.append("  ").append(names.getOrDefault(x.getDoctorId(), x.getDoctorId()))
                    .append(": ").append(x.getDescription()).append(System.lineSeparator());
        }
        return sb.toString();
    }

    /**
     * Nach Assistenz-WE: ein Ausgleichs-Werktag. Regeln:
     * <ul>
     *     <li>Entfällt, wenn der Assistenzarzt der einzige Assistenzarzt in gemeinsamen Abteilungen ist.</li>
     *     <li>Sonst: bevorzugt Freitag vor Sa-WE bzw. Montag nach WE, <strong>nur wenn</strong> an diesem Tag
     *     ein anderer Assistenzarzt in einer gemeinsamen Abteilung Stations-/Tagschicht hat (1A/2/3).</li>
     *     <li>Sonst: Kalenderlage; <strong>ohne</strong> Abstimmung mit den Diensten anderer Assistenzärzte;
     *     bei Teilzeit möglichst ein Ko-Tag außerhalb der gewählten Werktage.</li>
     * </ul>
     */
    public static String formatCompensatoryDaySuggestionsAfterWeekendWe(PlanningSnapshot snapshot,
                                                                        List<Doctor> doctors) {
        if (snapshot == null || snapshot.getSchedule() == null) {
            return Messages.get("report.no_schedule");
        }
        Map<String, ShiftSlot> slotById = snapshot.getSlots().stream()
                .collect(Collectors.toMap(ShiftSlot::getId, s -> s, (a, b) -> a));
        Map<String, String> names = doctors.stream()
                .collect(Collectors.toMap(Doctor::getId, Doctor::getFullName, (a, b) -> a));
        LocalDate periodStart = snapshot.getSchedule().getPeriodStart();
        LocalDate periodEnd = snapshot.getSchedule().getPeriodEnd();
        List<Assignment> assignments = snapshot.getSchedule().getAssignments();

        List<String> lines = new ArrayList<>();
        for (Assignment a : assignments) {
            ShiftSlot s = slotById.get(a.getShiftSlotId());
            if (s == null || s.getShiftType() != ShiftType.RESIDENT_WEEKEND_07_19) {
                continue;
            }
            Doctor doc = doctors.stream().filter(d -> d.getId().equals(a.getDoctorId())).findFirst().orElse(null);
            if (doc == null || doc.getRole() != Role.RESIDENT_DOCTOR || !doc.isActive()) {
                continue;
            }
            LocalDate weDay = s.getStart().toLocalDate();
            List<LocalDate> candidates = ResidentWeCompensatoryRules.compensatoryWeekdayCandidates(weDay, periodStart,
                    periodEnd);
            if (candidates.isEmpty()) {
                continue;
            }
            if (ResidentWeCompensatoryRules.isSoleResidentInSharedDepartments(doc, doctors)) {
                lines.add(Messages.get("report.compensatory_line_skip",
                        names.getOrDefault(a.getDoctorId(), a.getDoctorId()),
                        weDay,
                        COMPENSATORY_DAY_LABEL) + System.lineSeparator());
                continue;
            }
            LocalDate best = ResidentWeCompensatoryRules.pickCompensatoryWeekday(doc, weDay, candidates, assignments,
                    slotById, a.getDoctorId(), doctors);
            int others = ResidentWeCompensatoryRules.countOtherResidentsOnDuty(assignments, slotById, a.getDoctorId(),
                    best, doctors);
            String note = ResidentWeCompensatoryRules.compensatoryChoiceNote(doc, weDay, best, assignments, slotById,
                    a.getDoctorId(), doctors);
            lines.add(Messages.get("report.compensatory_line_pick",
                    names.getOrDefault(a.getDoctorId(), a.getDoctorId()),
                    weDay,
                    COMPENSATORY_DAY_LABEL,
                    best,
                    others,
                    note) + System.lineSeparator());
        }
        if (lines.isEmpty()) {
            return Messages.get("report.compensatory_none", COMPENSATORY_DAY_LABEL) + System.lineSeparator();
        }
        StringBuilder sb = new StringBuilder();
        sb.append(Messages.get("report.compensatory_intro", COMPENSATORY_DAY_LABEL))
                .append(System.lineSeparator());
        for (String line : lines) {
            sb.append(line);
        }
        return sb.toString();
    }
}

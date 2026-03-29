package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchedulerServiceNightTest {

    @Test
    void residentsCoverNightWhenNoNightDoctorInRoster() {
        Doctor res = new Doctor("r1", "Assist", "One", Role.RESIDENT_DOCTOR, 1.0);
        res.getEligibleShiftTypes().addAll(EnumSet.of(
                ShiftType.NIGHT_DUTY_19_07, ShiftType.NIGHT_DUTY_WEEKEND_19_07));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(res);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);

        var result = SchedulerService.buildSchedule(
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 1), data);
        Map<String, ShiftSlot> byId = result.slotById();
        assertEquals(1, result.getSchedule().getAssignments().size());
        // Ein Assistenzarzt erhält genau einen Tag-Slot (1/2/3), der Rest scheitert; + übrige Nicht-Nacht-Slots
        // (kein separater «full Hintergrund block»-Konflikt aus der Bundle-Phase — Pflicht-Hintergrund nur in ensure)
        assertEquals(13, result.getConflicts().size());
        var a = result.getSchedule().getAssignments().get(0);
        assertEquals(ShiftType.NIGHT_DUTY_19_07, byId.get(a.getShiftSlotId()).getShiftType());
        assertEquals("r1", a.getDoctorId());
    }

    @Test
    void nightDoctorPreferredWhenBothNightDoctorAndResidentExist() {
        Doctor night = new Doctor("n1", "Night", "Ober", Role.NIGHT_DOCTOR, 1.0);
        night.getEligibleShiftTypes().addAll(EnumSet.of(
                ShiftType.NIGHT_DUTY_19_07, ShiftType.NIGHT_DUTY_WEEKEND_19_07));
        Doctor res = new Doctor("r1", "Assist", "One", Role.RESIDENT_DOCTOR, 1.0);
        res.getEligibleShiftTypes().addAll(EnumSet.of(
                ShiftType.NIGHT_DUTY_19_07, ShiftType.NIGHT_DUTY_WEEKEND_19_07));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(night);
        data.getDoctors().add(res);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);

        var result = SchedulerService.buildSchedule(
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 1), data);
        Map<String, ShiftSlot> byId = result.slotById();
        String nightDocId = result.getSchedule().getAssignments().stream()
                .filter(x -> {
                    ShiftSlot s = byId.get(x.getShiftSlotId());
                    return s != null && s.getShiftType() == ShiftType.NIGHT_DUTY_19_07;
                })
                .findFirst().orElseThrow().getDoctorId();
        assertEquals("n1", nightDocId);
    }

    @Test
    void weekend8wSaturdayAndSundayBothAssignedWithTwoNightDoctors() {
        Doctor n1 = new Doctor("n1", "A", "One", Role.NIGHT_DOCTOR, 1.0);
        n1.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.NIGHT_DOCTOR));
        Doctor n2 = new Doctor("n2", "B", "Two", Role.NIGHT_DOCTOR, 1.0);
        n2.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.NIGHT_DOCTOR));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(n1);
        data.getDoctors().add(n2);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);
        /* Woche ohne AR-Feiertag unter der Woche (Ostermontag 6.4.2026 wäre sonst 8W). */
        LocalDate start = LocalDate.of(2026, 6, 1);
        LocalDate end = LocalDate.of(2026, 6, 7);
        var result = SchedulerService.buildSchedule(start, end, data);
        Map<String, ShiftSlot> byId = result.slotById();
        long we8Expected = result.getSlots().stream()
                .filter(s -> s.getShiftType() == ShiftType.NIGHT_DUTY_WEEKEND_19_07)
                .count();
        assertEquals(2, we8Expected);
        long we8Assigned = result.getSchedule().getAssignments().stream()
                .filter(a -> {
                    ShiftSlot s = byId.get(a.getShiftSlotId());
                    return s != null && s.getShiftType() == ShiftType.NIGHT_DUTY_WEEKEND_19_07;
                })
                .count();
        assertEquals(2, we8Assigned);
    }

    @Test
    void noConflictOnNightWhenNightDoctorAlone() {
        Doctor night = new Doctor("n1", "N", "One", Role.NIGHT_DOCTOR, 1.0);
        night.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.NIGHT_DOCTOR));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(night);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);
        var result = SchedulerService.buildSchedule(
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 1), data);
        assertFalse(result.getConflicts().stream()
                .anyMatch(c -> c.getShiftSlotId().startsWith("n-")));
    }

    @Test
    void hintergrundRotatesChiefThenLeadThenSenior_despiteLexicographicSeniorFirst() {
        Doctor chief = new Doctor("z-chief", "C", "One", Role.CHIEF_PHYSICIAN, 1.0);
        chief.setTrustBasedWorkingTime(true);
        chief.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.CHIEF_PHYSICIAN));
        Doctor lead = new Doctor("z-lead", "L", "Two", Role.LEAD_PHYSICIAN, 1.0);
        lead.setTrustBasedWorkingTime(true);
        lead.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.LEAD_PHYSICIAN));
        Doctor senior = new Doctor("a-senior", "S", "Three", Role.SENIOR_DOCTOR, 1.0);
        senior.setTrustBasedWorkingTime(true);
        senior.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.SENIOR_DOCTOR));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(senior);
        data.getDoctors().add(chief);
        data.getDoctors().add(lead);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);

        LocalDate start = LocalDate.of(2026, 4, 6);
        LocalDate end = LocalDate.of(2026, 4, 26);
        var result = SchedulerService.buildSchedule(start, end, data);
        Map<String, ShiftSlot> byId = result.slotById();
        assertEquals("z-chief", doctorIdForHintergrundWeekdayMonday(result.getSchedule().getAssignments(), byId,
                LocalDate.of(2026, 4, 6)));
        assertEquals("z-lead", doctorIdForHintergrundWeekdayMonday(result.getSchedule().getAssignments(), byId,
                LocalDate.of(2026, 4, 13)));
        assertEquals("a-senior", doctorIdForHintergrundWeekdayMonday(result.getSchedule().getAssignments(), byId,
                LocalDate.of(2026, 4, 20)));
    }

    private static String doctorIdForHintergrundWeekdayMonday(List<Assignment> assignments,
                                                              Map<String, ShiftSlot> byId,
                                                              LocalDate weekMonday) {
        return assignments.stream()
                .filter(a -> {
                    ShiftSlot s = byId.get(a.getShiftSlotId());
                    return s != null
                            && s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY
                            && s.getStart().toLocalDate().with(DayOfWeek.MONDAY).equals(weekMonday);
                })
                .findFirst()
                .map(Assignment::getDoctorId)
                .orElseThrow();
    }

    @Test
    void hintergrundWeekBundle_assignsSameDoctorToAllH1AndH2InCalendarWeek() {
        Doctor a = new Doctor("a", "Alpha", "One", Role.CHIEF_PHYSICIAN, 1.0);
        a.setTrustBasedWorkingTime(true);
        a.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.CHIEF_PHYSICIAN));
        Doctor b = new Doctor("b", "Beta", "Two", Role.CHIEF_PHYSICIAN, 1.0);
        b.setTrustBasedWorkingTime(true);
        b.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.CHIEF_PHYSICIAN));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(a);
        data.getDoctors().add(b);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);

        LocalDate start = LocalDate.of(2026, 4, 6);
        LocalDate end = LocalDate.of(2026, 4, 12);
        var result = SchedulerService.buildSchedule(start, end, data);
        Map<String, ShiftSlot> byId = result.slotById();
        List<Assignment> hg = result.getSchedule().getAssignments().stream()
                .filter(as -> {
                    ShiftSlot s = byId.get(as.getShiftSlotId());
                    return s != null
                            && (s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY
                            || s.getShiftType() == ShiftType.HINTERGRUND_WEEKEND);
                })
                .toList();
        assertFalse(hg.isEmpty());
        String doctorId = hg.get(0).getDoctorId();
        assertTrue(hg.stream().allMatch(x -> x.getDoctorId().equals(doctorId)));
    }

    @Test
    void threeSeniorDoctors_hintergrundStillOneDoctorPerWeek() {
        Doctor a = new Doctor("a", "S", "One", Role.SENIOR_DOCTOR, 1.0);
        a.setTrustBasedWorkingTime(true);
        a.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.SENIOR_DOCTOR));
        Doctor b = new Doctor("b", "S", "Two", Role.SENIOR_DOCTOR, 1.0);
        b.setTrustBasedWorkingTime(true);
        b.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.SENIOR_DOCTOR));
        Doctor c = new Doctor("c", "S", "Three", Role.SENIOR_DOCTOR, 1.0);
        c.setTrustBasedWorkingTime(true);
        c.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.SENIOR_DOCTOR));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(a);
        data.getDoctors().add(b);
        data.getDoctors().add(c);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);

        LocalDate start = LocalDate.of(2026, 4, 6);
        LocalDate end = LocalDate.of(2026, 4, 12);
        var result = SchedulerService.buildSchedule(start, end, data);
        Map<String, ShiftSlot> byId = result.slotById();
        List<Assignment> hg = result.getSchedule().getAssignments().stream()
                .filter(as -> {
                    ShiftSlot s = byId.get(as.getShiftSlotId());
                    return s != null
                            && (s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY
                            || s.getShiftType() == ShiftType.HINTERGRUND_WEEKEND);
                })
                .toList();
        assertFalse(hg.isEmpty());
        String doctorId = hg.get(0).getDoctorId();
        assertTrue(hg.stream().allMatch(x -> x.getDoctorId().equals(doctorId)));
    }

    @Test
    void twoChiefs_twoWeeks_allHintergrundSlotsAssigned() {
        Doctor a = new Doctor("a", "Alpha", "One", Role.CHIEF_PHYSICIAN, 1.0);
        a.setTrustBasedWorkingTime(true);
        a.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.CHIEF_PHYSICIAN));
        Doctor b = new Doctor("b", "Beta", "Two", Role.CHIEF_PHYSICIAN, 1.0);
        b.setTrustBasedWorkingTime(true);
        b.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.CHIEF_PHYSICIAN));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(a);
        data.getDoctors().add(b);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);

        LocalDate start = LocalDate.of(2026, 4, 6);
        LocalDate end = LocalDate.of(2026, 4, 19);
        var result = SchedulerService.buildSchedule(start, end, data);
        Map<String, ShiftSlot> byId = result.slotById();
        long h1Expected = result.getSlots().stream()
                .filter(s -> s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY)
                .count();
        long h1Assigned = result.getSchedule().getAssignments().stream()
                .filter(as -> {
                    ShiftSlot s = byId.get(as.getShiftSlotId());
                    return s != null && s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY;
                })
                .count();
        assertEquals(h1Expected, h1Assigned);
        assertFalse(result.getConflicts().stream()
                .anyMatch(c -> c.getMessage() != null && c.getMessage().contains("nur H1/H2 zugewiesen")));
    }

    /**
     * Ein Chefarzt allein: zweite direkt folgende Hintergrund-Woche verletzt «keine zwei Wochen hintereinander»
     * — zweite Woche bleibt ohne gültigen Kandidaten (Konflikt).
     */
    @Test
    void oneChief_twoConsecutiveIsoWeeks_reportsMandatoryConflict() {
        Doctor a = new Doctor("a", "Alpha", "One", Role.CHIEF_PHYSICIAN, 1.0);
        a.setTrustBasedWorkingTime(true);
        a.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.CHIEF_PHYSICIAN));
        HospitalDataset data = new HospitalDataset();
        data.getDoctors().add(a);
        data.getPlanningSettings().setGenerateWeeklyBackupSlots(false);

        LocalDate start = LocalDate.of(2026, 4, 6);
        LocalDate end = LocalDate.of(2026, 4, 19);
        var result = SchedulerService.buildSchedule(start, end, data);
        assertTrue(result.getConflicts().stream()
                .anyMatch(c -> c.getMessage() != null
                        && c.getMessage().contains("Kein Chefarzt/Leitender/Oberarzt kann die Pflicht-Hintergrund-Woche")));
    }
}

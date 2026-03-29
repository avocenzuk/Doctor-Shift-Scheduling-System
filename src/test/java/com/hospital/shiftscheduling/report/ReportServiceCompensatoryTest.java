package com.hospital.shiftscheduling.report;

import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.PlanningSnapshot;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.Schedule;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.service.DoctorDefaults;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportServiceCompensatoryTest {

    @Test
    void soleResidentInDepartment_noCompensatoryRequired() {
        Doctor r1 = new Doctor("r1", "Only", "Resident", Role.RESIDENT_DOCTOR, 1.0);
        r1.getDepartmentIds().add("d1");
        r1.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.RESIDENT_DOCTOR));

        LocalDate sun = LocalDate.of(2026, 3, 8);
        ShiftSlot we = new ShiftSlot("we1", ShiftType.RESIDENT_WEEKEND_07_19,
                LocalDateTime.of(sun, LocalTime.of(7, 0)),
                LocalDateTime.of(sun, LocalTime.of(19, 0)));
        Schedule sch = new Schedule(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), new ArrayList<>());
        sch.getAssignments().add(new Assignment("r1", "we1"));
        PlanningSnapshot snap = new PlanningSnapshot(sch, List.of(we), List.of());

        String rep = ReportService.formatCompensatoryDaySuggestionsAfterWeekendWe(snap, List.of(r1));
        assertTrue(rep.contains(ReportService.COMPENSATORY_DAY_LABEL)
                        && (rep.contains("einziger Assistenzarzt") || rep.contains("entfällt")),
                rep);
    }

    @Test
    void colleagueOnFridayBeforeSaturdayWe_prefersFridayWhenCoverageHighestInPool() {
        Doctor r1 = new Doctor("r1", "WE", "Doc", Role.RESIDENT_DOCTOR, 1.0);
        r1.getDepartmentIds().add("d1");
        Doctor r2 = new Doctor("r2", "Fri", "Colleague", Role.RESIDENT_DOCTOR, 1.0);
        r2.getDepartmentIds().add("d1");

        LocalDate fri = LocalDate.of(2026, 3, 6);
        LocalDate sat = LocalDate.of(2026, 3, 7);
        ShiftSlot we = new ShiftSlot("we1", ShiftType.RESIDENT_WEEKEND_07_19,
                LocalDateTime.of(sat, LocalTime.of(7, 0)),
                LocalDateTime.of(sat, LocalTime.of(19, 0)));
        ShiftSlot r2fri = new ShiftSlot("r2f", ShiftType.RESIDENT_DEPARTMENT_08_17,
                LocalDateTime.of(fri, LocalTime.of(8, 0)),
                LocalDateTime.of(fri, LocalTime.of(17, 0)));

        List<ShiftSlot> slots = new ArrayList<>(List.of(we, r2fri));
        Schedule sch = new Schedule(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), new ArrayList<>());
        sch.getAssignments().add(new Assignment("r1", "we1"));
        sch.getAssignments().add(new Assignment("r2", "r2f"));

        PlanningSnapshot snap = new PlanningSnapshot(sch, slots, List.of());
        String rep = ReportService.formatCompensatoryDaySuggestionsAfterWeekendWe(snap, List.of(r1, r2));
        assertTrue(rep.contains("2026-03-06") && rep.contains("WE Doc")
                        && rep.contains(ReportService.COMPENSATORY_DAY_LABEL),
                rep);
        assertTrue(rep.contains("vor WE") || rep.contains("Abteilungs-Kollege"),
                rep);
    }
}

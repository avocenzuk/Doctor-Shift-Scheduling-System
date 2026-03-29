package com.hospital.shiftscheduling.service;

import com.hospital.shiftscheduling.model.Department;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.PlanningSettings;
import com.hospital.shiftscheduling.model.Role;

import java.util.Set;

/**
 * Demo dataset for SVAR (replace via JSON as needed).
 */
public final class SampleDataFactory {

    /** Stabile IDs — Namen wie in der Klinik. */
    private static final Set<String> ALL_STATION_IDS = Set.of(
            "d1", "d2", "d3", "d4", "d5", "d6", "d7");

    private SampleDataFactory() {
    }

    public static HospitalDataset createDemoDataset() {
        HospitalDataset d = new HospitalDataset();
        d.getDepartments().add(new Department("d1", "Akutstation"));
        d.getDepartments().add(new Department("d2", "Subakutstation"));
        d.getDepartments().add(new Department("d3", "Psychotherapiestation"));
        d.getDepartments().add(new Department("d4", "Privatstation"));
        d.getDepartments().add(new Department("d5", "Gerontostation"));
        d.getDepartments().add(new Department("d6", "Suchtstation"));
        d.getDepartments().add(new Department("d7", "Allgemeinstation"));

        /* Drei Assistenzärzte Akut, zwei Subakut — je genau eine Hauptabteilung. */
        d.getDoctors().add(resident("doc-r1", "Resident1", "Demo", 1.0, "d1"));
        d.getDoctors().add(resident("doc-r2", "Resident2", "Demo", 1.0, "d1"));
        d.getDoctors().add(resident("doc-r3", "Resident3", "Demo", 1.0, "d1"));
        d.getDoctors().add(resident("doc-r4", "Resident4", "Demo", 1.0, "d2"));
        d.getDoctors().add(resident("doc-r5", "Resident5", "Demo", 1.0, "d2"));

        d.getDoctors().add(doctor("doc-s1", "Night", "One", Role.NIGHT_DOCTOR, 1.0, ALL_STATION_IDS));
        d.getDoctors().add(doctor("doc-s2", "Night", "Two", Role.NIGHT_DOCTOR, 1.0, Set.of("d2")));
        d.getDoctors().add(doctor("doc-s3", "Senior", "No night", Role.SENIOR_DOCTOR, 1.0, ALL_STATION_IDS));

        Doctor lead = doctor("doc-l1", "Lead", "Demo", Role.LEAD_PHYSICIAN, 1.0, Set.of("d1"));
        lead.setTrustBasedWorkingTime(true);
        d.getDoctors().add(lead);

        Doctor chief = doctor("doc-c1", "Chief", "Demo", Role.CHIEF_PHYSICIAN, 1.0, ALL_STATION_IDS);
        chief.setTrustBasedWorkingTime(true);
        d.getDoctors().add(chief);

        PlanningSettings ps = new PlanningSettings();
        ps.setMaxWeeklyWorkingHours(52);
        d.setPlanningSettings(ps);
        return d;
    }

    private static Doctor resident(String id, String firstName, String lastName, double fte, String primaryDeptId) {
        Doctor doc = new Doctor(id, firstName, lastName, Role.RESIDENT_DOCTOR, fte);
        doc.setPrimaryDepartmentId(primaryDeptId);
        doc.getDepartmentIds().clear();
        doc.getDepartmentIds().add(primaryDeptId);
        doc.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(Role.RESIDENT_DOCTOR));
        doc.setTrustBasedWorkingTime(DoctorDefaults.trustBasedForRole(Role.RESIDENT_DOCTOR));
        return doc;
    }

    private static Doctor doctor(String id, String firstName, String lastName, Role role, double fte,
                                 Set<String> deptIds) {
        Doctor doc = new Doctor(id, firstName, lastName, role, fte);
        doc.getDepartmentIds().addAll(deptIds);
        doc.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(role));
        doc.setTrustBasedWorkingTime(DoctorDefaults.trustBasedForRole(role));
        return doc;
    }
}

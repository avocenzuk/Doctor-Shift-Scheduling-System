package com.hospital.shiftscheduling.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Dataset for persistence: doctors, departments, absences, settings.
 */
public final class HospitalDataset {

    private List<Department> departments = new ArrayList<>();
    private List<Doctor> doctors = new ArrayList<>();
    private List<Absence> absences = new ArrayList<>();
    private PlanningSettings planningSettings = new PlanningSettings();

    public List<Department> getDepartments() {
        return departments;
    }

    public void setDepartments(List<Department> departments) {
        this.departments = departments != null ? departments : new ArrayList<>();
    }

    public List<Doctor> getDoctors() {
        return doctors;
    }

    public void setDoctors(List<Doctor> doctors) {
        this.doctors = doctors != null ? doctors : new ArrayList<>();
    }

    public List<Absence> getAbsences() {
        return absences;
    }

    public void setAbsences(List<Absence> absences) {
        this.absences = absences != null ? absences : new ArrayList<>();
    }

    public PlanningSettings getPlanningSettings() {
        return planningSettings;
    }

    public void setPlanningSettings(PlanningSettings planningSettings) {
        this.planningSettings = planningSettings != null ? planningSettings : new PlanningSettings();
    }
}

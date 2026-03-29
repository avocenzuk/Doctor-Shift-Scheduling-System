package com.hospital.shiftscheduling.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.DayOfWeek;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Doctor: first/last name, role, FTE, departments, allowed shift types, status.
 */
public final class Doctor {

    private String id;
    private String firstName = "";
    private String lastName = "";
    private Role role;
    /** Employment rate, typically 0.0–1.0 */
    private double fte;
    private Set<String> departmentIds = new HashSet<>();
    /**
     * Für {@link Role#RESIDENT_DOCTOR}: Stammbetrieb / Hauptabteilung (Stationsdienst „2“).
     * Sollte gesetzt sein, wenn der Assistenzarzt planbar ist.
     */
    private String primaryDepartmentId;
    /** Which shift types this doctor may cover */
    private Set<ShiftType> eligibleShiftTypes = new HashSet<>();
    /** Trust-based working time (Vertrauensarbeitszeit) for lead/chief/Oberarzt (Hintergrund + Tagdienst) */
    private boolean trustBasedWorkingTime;
    private boolean active = true;
    /** Nur für {@link Role#NIGHT_DOCTOR}: bevorzugte Wochentage für Nachtdienst */
    private NightShiftPreference nightShiftPreference = NightShiftPreference.NONE;
    /**
     * Mo–So (Namen {@link java.time.DayOfWeek#name()}), an denen der Arzt planbar ist.
     * Bei FTE &lt; 1,0: Pflicht; Werktage (Mo–Fr) gemäß {@link FteRules#expectedWeekdaySelections(double)},
     * optional zusätzlich Sa/So (z. B. H2). Bei FTE 1,0 leer = alle Tage erlaubt.
     */
    private Set<String> preferredWeekdays = new HashSet<>();

    /** Legacy JSON field — migrated to firstName/lastName on load */
    @JsonProperty(value = "fullName", access = JsonProperty.Access.WRITE_ONLY)
    private String legacyFullName;

    public Doctor() {
    }

    public Doctor(String id, String firstName, String lastName, Role role, double fte) {
        this.id = Objects.requireNonNull(id);
        this.firstName = firstName != null ? firstName : "";
        this.lastName = lastName != null ? lastName : "";
        this.role = Objects.requireNonNull(role);
        this.fte = fte;
        FteRules.fillDefaultWeekdaysIfEmpty(this);
    }

    /**
     * Call after loading from JSON to split legacy {@code fullName} into first/last.
     */
    public void normalizeAfterLoad() {
        if (legacyFullName != null && !legacyFullName.isBlank()) {
            boolean emptyFirst = firstName == null || firstName.isBlank();
            boolean emptyLast = lastName == null || lastName.isBlank();
            if (emptyFirst && emptyLast) {
                String[] p = legacyFullName.trim().split("\\s+", 2);
                firstName = p[0];
                lastName = p.length > 1 ? p[1] : "";
            }
        }
        legacyFullName = null;
        if (firstName == null) {
            firstName = "";
        }
        if (lastName == null) {
            lastName = "";
        }
        FteRules.fillDefaultWeekdaysIfEmpty(this);
        migratePrimaryDepartmentIfSingleLegacyDept();
    }

    private void migratePrimaryDepartmentIfSingleLegacyDept() {
        if (role != Role.RESIDENT_DOCTOR) {
            return;
        }
        if (primaryDepartmentId != null && !primaryDepartmentId.isBlank()) {
            return;
        }
        if (departmentIds == null || departmentIds.size() != 1) {
            return;
        }
        primaryDepartmentId = departmentIds.iterator().next();
    }

    /**
     * Hauptabteilung für Assistenz; Fallback: genau ein Eintrag in {@link #departmentIds} (ältere Daten).
     */
    @JsonIgnore
    public String getEffectivePrimaryDepartmentId() {
        if (role != Role.RESIDENT_DOCTOR) {
            return null;
        }
        if (primaryDepartmentId != null && !primaryDepartmentId.isBlank()) {
            return primaryDepartmentId;
        }
        if (departmentIds != null && departmentIds.size() == 1) {
            return departmentIds.iterator().next();
        }
        return null;
    }

    @JsonIgnore
    public String getFullName() {
        String a = firstName != null ? firstName.trim() : "";
        String b = lastName != null ? lastName.trim() : "";
        if (a.isEmpty() && b.isEmpty()) {
            return "";
        }
        return (a + " " + b).trim();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName != null ? firstName : "";
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName != null ? lastName : "";
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public double getFte() {
        return fte;
    }

    public void setFte(double fte) {
        this.fte = fte;
    }

    public Set<String> getDepartmentIds() {
        return departmentIds;
    }

    public void setDepartmentIds(Set<String> departmentIds) {
        this.departmentIds = departmentIds != null ? departmentIds : new HashSet<>();
    }

    public String getPrimaryDepartmentId() {
        return primaryDepartmentId;
    }

    public void setPrimaryDepartmentId(String primaryDepartmentId) {
        this.primaryDepartmentId = primaryDepartmentId;
    }

    public Set<ShiftType> getEligibleShiftTypes() {
        return eligibleShiftTypes;
    }

    public void setEligibleShiftTypes(Set<ShiftType> eligibleShiftTypes) {
        this.eligibleShiftTypes = eligibleShiftTypes != null ? eligibleShiftTypes : new HashSet<>();
    }

    public boolean isTrustBasedWorkingTime() {
        return trustBasedWorkingTime;
    }

    public void setTrustBasedWorkingTime(boolean trustBasedWorkingTime) {
        this.trustBasedWorkingTime = trustBasedWorkingTime;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public NightShiftPreference getNightShiftPreference() {
        return nightShiftPreference != null ? nightShiftPreference : NightShiftPreference.NONE;
    }

    public void setNightShiftPreference(NightShiftPreference nightShiftPreference) {
        this.nightShiftPreference = nightShiftPreference != null ? nightShiftPreference : NightShiftPreference.NONE;
    }

    public Set<String> getPreferredWeekdays() {
        if (preferredWeekdays == null) {
            preferredWeekdays = new HashSet<>();
        }
        return preferredWeekdays;
    }

    public void setPreferredWeekdays(Set<String> preferredWeekdays) {
        this.preferredWeekdays = preferredWeekdays != null ? preferredWeekdays : new HashSet<>();
    }

    /** true, wenn die Schicht am Starttag auf einen gewünschten Wochentag fällt (FTE &lt; 1). */
    public boolean isPreferredStartDay(DayOfWeek dayOfWeek) {
        if (FteRules.isFullTime(fte)) {
            return true;
        }
        if (getPreferredWeekdays().isEmpty()) {
            return false;
        }
        return getPreferredWeekdays().contains(dayOfWeek.name());
    }
}

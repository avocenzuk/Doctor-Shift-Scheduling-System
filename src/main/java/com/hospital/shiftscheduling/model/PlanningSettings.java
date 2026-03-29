package com.hospital.shiftscheduling.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Planning and constraint settings (labour law / internal SVAR rules).
 */
public final class PlanningSettings {

    /** Minimum rest between duties, hours */
    private double minRestHoursBetweenDuties = 11.0;
    /** Maximum hours per calendar week (Obergrenze neben FTE-Skalierung) */
    private double maxWeeklyWorkingHours = 50.0;
    /** Referenz Vollzeit: 48 h/Woche; effektives Limit = min(maxWeekly, FTE × diese Zahl) ohne Vertrauenszeit */
    private double referenceFullTimeWeeklyHours = 48.0;
    /** Max consecutive days with duties */
    private int maxConsecutiveDutyDays = 6;
    /** Prohibit two consecutive Hintergrunddienst weeks */
    private boolean prohibitConsecutiveBackupWeeks = true;
    /** Generate one backup slot per week in the period */
    private boolean generateWeeklyBackupSlots = true;
    /** Equivalent hours for weekly backup (for weekly cap) */
    private double backupEquivalentWeeklyHours = 40.0;
    /**
     * Feiertage (yyyy-MM-dd): ein Werktag mit Feiertag wird wie Wochenende geplant — nur Assist.-WE,
     * Nacht „8W“, H2 (08–20); keine Mo–Fr-„9“/„1“, kein H1, keine Assistenz-„1A“/„2“/„3“, keine Werktagsnacht „8“.
     */
    private List<String> publicHolidayDates = new ArrayList<>();
    /**
     * Zusätzlich Feiertage Kanton Appenzell Ausserrhoden (CH): bewegliche Feiertage + 1. Mai usw.,
     * vereinigt mit {@link #publicHolidayDates}.
     */
    private boolean useAppenzellAusserrhodenHolidayCalendar = true;
    /**
     * Anzahl Assistenzarzt-„2“-Slots (08:00–17:00) pro Werktag — mehrere Assistenzärzte parallel.
     */
    private int residentDepartmentSlotsPerWeekday = 8;
    /**
     * Pflicht-WE (je Sa/So ein Slot): bei letzter Zuweisung Stunden-/Ruhe-Check lockern, sonst bleiben
     * Wochenenden oft unbesetzt (Rotation).
     */
    private boolean mandatoryResidentWeekendWeRelaxConstraints = true;
    /**
     * Pflicht-Hintergrund (H1+H2 als ein Block pro Kalenderwoche): zweite Zuweisung mit gelockerten
     * Wochenstunden und Werktags-Präferenz (Teilzeit). Zwei aufeinanderfolgende Hintergrund-Wochen pro Arzt
     * bleiben durch {@link #prohibitConsecutiveBackupWeeks} gesperrt.
     */
    private boolean mandatoryHintergrundBundleRelaxConstraints = true;
    /**
     * Pflicht-WE-Nacht „8W“ (je Sa und So ein Slot): bei Nachbesetzung Mindestpause/Wochenstunden lockern,
     * sonst bleiben Wochenend-Nächte oft unbesetzt.
     */
    private boolean mandatoryWeekend8wRelaxConstraints = true;

    public double getMinRestHoursBetweenDuties() {
        return minRestHoursBetweenDuties;
    }

    public void setMinRestHoursBetweenDuties(double minRestHoursBetweenDuties) {
        this.minRestHoursBetweenDuties = minRestHoursBetweenDuties;
    }

    public double getMaxWeeklyWorkingHours() {
        return maxWeeklyWorkingHours;
    }

    public void setMaxWeeklyWorkingHours(double maxWeeklyWorkingHours) {
        this.maxWeeklyWorkingHours = maxWeeklyWorkingHours;
    }

    public double getReferenceFullTimeWeeklyHours() {
        return referenceFullTimeWeeklyHours;
    }

    public void setReferenceFullTimeWeeklyHours(double referenceFullTimeWeeklyHours) {
        this.referenceFullTimeWeeklyHours = referenceFullTimeWeeklyHours;
    }

    public int getMaxConsecutiveDutyDays() {
        return maxConsecutiveDutyDays;
    }

    public void setMaxConsecutiveDutyDays(int maxConsecutiveDutyDays) {
        this.maxConsecutiveDutyDays = maxConsecutiveDutyDays;
    }

    public boolean isProhibitConsecutiveBackupWeeks() {
        return prohibitConsecutiveBackupWeeks;
    }

    public void setProhibitConsecutiveBackupWeeks(boolean prohibitConsecutiveBackupWeeks) {
        this.prohibitConsecutiveBackupWeeks = prohibitConsecutiveBackupWeeks;
    }

    public boolean isGenerateWeeklyBackupSlots() {
        return generateWeeklyBackupSlots;
    }

    public void setGenerateWeeklyBackupSlots(boolean generateWeeklyBackupSlots) {
        this.generateWeeklyBackupSlots = generateWeeklyBackupSlots;
    }

    public double getBackupEquivalentWeeklyHours() {
        return backupEquivalentWeeklyHours;
    }

    public void setBackupEquivalentWeeklyHours(double backupEquivalentWeeklyHours) {
        this.backupEquivalentWeeklyHours = backupEquivalentWeeklyHours;
    }

    public List<String> getPublicHolidayDates() {
        return publicHolidayDates;
    }

    public void setPublicHolidayDates(List<String> publicHolidayDates) {
        this.publicHolidayDates = publicHolidayDates != null ? publicHolidayDates : new ArrayList<>();
    }

    public boolean isUseAppenzellAusserrhodenHolidayCalendar() {
        return useAppenzellAusserrhodenHolidayCalendar;
    }

    public void setUseAppenzellAusserrhodenHolidayCalendar(boolean useAppenzellAusserrhodenHolidayCalendar) {
        this.useAppenzellAusserrhodenHolidayCalendar = useAppenzellAusserrhodenHolidayCalendar;
    }

    public int getResidentDepartmentSlotsPerWeekday() {
        return residentDepartmentSlotsPerWeekday;
    }

    public void setResidentDepartmentSlotsPerWeekday(int residentDepartmentSlotsPerWeekday) {
        this.residentDepartmentSlotsPerWeekday = Math.max(1, residentDepartmentSlotsPerWeekday);
    }

    public boolean isMandatoryResidentWeekendWeRelaxConstraints() {
        return mandatoryResidentWeekendWeRelaxConstraints;
    }

    public void setMandatoryResidentWeekendWeRelaxConstraints(boolean mandatoryResidentWeekendWeRelaxConstraints) {
        this.mandatoryResidentWeekendWeRelaxConstraints = mandatoryResidentWeekendWeRelaxConstraints;
    }

    public boolean isMandatoryHintergrundBundleRelaxConstraints() {
        return mandatoryHintergrundBundleRelaxConstraints;
    }

    public void setMandatoryHintergrundBundleRelaxConstraints(boolean mandatoryHintergrundBundleRelaxConstraints) {
        this.mandatoryHintergrundBundleRelaxConstraints = mandatoryHintergrundBundleRelaxConstraints;
    }

    public boolean isMandatoryWeekend8wRelaxConstraints() {
        return mandatoryWeekend8wRelaxConstraints;
    }

    public void setMandatoryWeekend8wRelaxConstraints(boolean mandatoryWeekend8wRelaxConstraints) {
        this.mandatoryWeekend8wRelaxConstraints = mandatoryWeekend8wRelaxConstraints;
    }
}

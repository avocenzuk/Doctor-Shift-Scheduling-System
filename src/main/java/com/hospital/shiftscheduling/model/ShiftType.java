package com.hospital.shiftscheduling.model;

import java.time.LocalTime;

/**
 * Duty types: weekday vs weekend day/late/night (PEP Dienst-Legende), plus weekly backup.
 */
public enum ShiftType {
    /** Tagdienst „1“: Mo–Fr 07:00–16:00 (Assistenzarzt) */
    DAY_DUTY_07_16,
    /** Spätdienst (PEP „3“): 10:30–19:00 (Anschluss an Nacht 19:00) */
    LATE_DUTY_10_30_19,
    /** Nachtdienst Werktag (Nachtarzt „8“): 19:00–07:00 Folgetag */
    NIGHT_DUTY_19_07,
    /** Same window as day duty but Saturday/Sunday (Tagdienst Wochenende–style) */
    DAY_DUTY_WEEKEND_07_16,
    /** Late duty on Saturday/Sunday */
    LATE_DUTY_WEEKEND_10_30_19,
    /**
     * Nachtdienst WE/Feiertag (Nachtarzt „8W“): 19:00–07:00 Folgetag.
     * Zuordnung zum Kalendertag nur nach <strong>Beginn</strong>: Start Sa → „Samstag“, Start So → „Sonntag“;
     * das Ende (Folgetag morgens) ändert die Einordnung nicht.
     */
    NIGHT_DUTY_WEEKEND_19_07,
    /** Weekly backup (Hintergrunddienst): senior, lead, chief */
    BACKUP_ON_CALL_WEEK,
    /** Chefarzt / Leitender: Mo–Fr 08:00–17:00 (PEP „9“) */
    CHIEF_LEAD_DAY_08_17,
    /** Oberarzt: Stationsdienst Mo–Fr 08:00–17:00 (PEP „1“) */
    SENIOR_DAY_08_17,
    /** Hintergrunddienst unter der Woche (PEP „H1“ unter „9“): Mo–Fr Abend bis Folgetag 08:00 */
    HINTERGRUND_WEEKDAY,
    /** Hintergrund am Wochenende (PEP „H2“) */
    HINTERGRUND_WEEKEND,
    /** Assistenzarzt Stationsarbeit „2“: Mo–Fr 08:00–17:00 (mehrere Slots pro Tag möglich) */
    RESIDENT_DEPARTMENT_08_17,
    /** Assistenzarzt Wochenende: Sa/So 07:00–19:00 (PEP „WE“) */
    RESIDENT_WEEKEND_07_19
    ;

    public LocalTime dayStartTime() {
        return switch (this) {
            case DAY_DUTY_07_16 -> LocalTime.of(7, 0);
            case DAY_DUTY_WEEKEND_07_16 -> LocalTime.of(7, 0);
            case LATE_DUTY_10_30_19, LATE_DUTY_WEEKEND_10_30_19 -> LocalTime.of(10, 30);
            case NIGHT_DUTY_19_07, NIGHT_DUTY_WEEKEND_19_07 -> LocalTime.of(19, 0);
            case BACKUP_ON_CALL_WEEK -> LocalTime.MIDNIGHT;
            case CHIEF_LEAD_DAY_08_17, SENIOR_DAY_08_17 -> LocalTime.of(8, 0);
            case HINTERGRUND_WEEKDAY -> LocalTime.of(18, 0);
            case HINTERGRUND_WEEKEND -> LocalTime.of(8, 0);
            case RESIDENT_DEPARTMENT_08_17 -> LocalTime.of(8, 0);
            case RESIDENT_WEEKEND_07_19 -> LocalTime.of(7, 0);
        };
    }

    public LocalTime dayEndTime() {
        return switch (this) {
            case DAY_DUTY_07_16 -> LocalTime.of(16, 0);
            case DAY_DUTY_WEEKEND_07_16 -> LocalTime.of(16, 0);
            case LATE_DUTY_10_30_19, LATE_DUTY_WEEKEND_10_30_19 -> LocalTime.of(19, 0);
            case NIGHT_DUTY_19_07, NIGHT_DUTY_WEEKEND_19_07 -> LocalTime.of(7, 0);
            case BACKUP_ON_CALL_WEEK -> LocalTime.of(23, 59);
            case CHIEF_LEAD_DAY_08_17, SENIOR_DAY_08_17 -> LocalTime.of(17, 0);
            case HINTERGRUND_WEEKDAY -> LocalTime.of(8, 0);
            case HINTERGRUND_WEEKEND -> LocalTime.of(20, 0);
            case RESIDENT_DEPARTMENT_08_17 -> LocalTime.of(17, 0);
            case RESIDENT_WEEKEND_07_19 -> LocalTime.of(19, 0);
        };
    }
}

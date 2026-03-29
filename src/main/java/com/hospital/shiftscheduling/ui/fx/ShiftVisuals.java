package com.hospital.shiftscheduling.ui.fx;

import com.hospital.shiftscheduling.model.AbsenceType;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.model.ShiftType;
import javafx.scene.paint.Color;

/**
 * PEP-Dienstplan: Kurzcodes und Farben hängen von der {@link Role} ab (wie im echten PEP-Roster).
 */
public final class ShiftVisuals {

    private ShiftVisuals() {
    }

    /**
     * PEP-Kürzel je Rolle (Assist.: „1“ Früh, „2“ Station, „3“ Spät, „WE“; Nacht „8“/„8W“; …).
     */
    public static String shortCode(ShiftType type, Role role) {
        Role r = role != null ? role : Role.RESIDENT_DOCTOR;
        return switch (type) {
            case BACKUP_ON_CALL_WEEK -> switch (r) {
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> "BW";
                case SENIOR_DOCTOR -> "BW";
                case RESIDENT_DOCTOR -> "P1";
                case NIGHT_DOCTOR -> "N";
            };
            case CHIEF_LEAD_DAY_08_17 -> switch (r) {
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> "9";
                default -> "9";
            };
            case SENIOR_DAY_08_17 -> switch (r) {
                case SENIOR_DOCTOR -> "1";
                default -> "1";
            };
            case HINTERGRUND_WEEKDAY -> "H1";
            case HINTERGRUND_WEEKEND -> "H2";
            case RESIDENT_DEPARTMENT_08_17 -> "2";
            case RESIDENT_WEEKEND_07_19 -> "WE";
            case DAY_DUTY_07_16 -> switch (r) {
                case RESIDENT_DOCTOR -> "1A";
                case NIGHT_DOCTOR, SENIOR_DOCTOR -> "·";
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> "8";
            };
            case LATE_DUTY_10_30_19, LATE_DUTY_WEEKEND_10_30_19 -> "3";
            case NIGHT_DUTY_19_07 -> r == Role.NIGHT_DOCTOR ? "8" : "N";
            case NIGHT_DUTY_WEEKEND_19_07 -> r == Role.NIGHT_DOCTOR ? "8W" : "N";
            case DAY_DUTY_WEEKEND_07_16 -> switch (r) {
                case RESIDENT_DOCTOR -> "1W";
                case NIGHT_DOCTOR -> "TH";
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN, SENIOR_DOCTOR -> "TH";
            };
        };
    }

    /** Referenz: Darstellung wie Assistenzarzt. */
    public static String shortCode(ShiftType type) {
        return shortCode(type, Role.RESIDENT_DOCTOR);
    }

    public static String description(ShiftType type) {
        return switch (type) {
            case DAY_DUTY_07_16 ->
                    "Assistenz Frühdienst „1A“ (07:00–16:00): Rotation, ein Assistenzarzt pro Werktag — nicht Oberarzt „1“";
            case LATE_DUTY_10_30_19 -> "Spätdienst (3) nur Assist., 10:30–19:00";
            case NIGHT_DUTY_19_07 ->
                    "Nacht Werktag: Nachtarzt „8“, Assistenzarzt „N“ — 19:00–07:00";
            case NIGHT_DUTY_WEEKEND_19_07 ->
                    "Nacht WE/Feiertag: Nachtarzt „8W“, Assistenzarzt „N“ — 19:00–07:00";
            case DAY_DUTY_WEEKEND_07_16 -> "Tag WE (1W/TH) Sa/So — Assist. nur 1W";
            case LATE_DUTY_WEEKEND_10_30_19 -> "Spätdienst WE (nicht genutzt)";
            case BACKUP_ON_CALL_WEEK -> "Pikett (BW/P1 je nach Rolle)";
            case CHIEF_LEAD_DAY_08_17 -> "Chefarzt/Leitender Tag „9“ Mo–Fr 08:00–17:00";
            case SENIOR_DAY_08_17 ->
                    "Oberarzt Stationsdienst „1“ (08:00–17:00): regulärer Werktag, kein Assistenz-Frühdienst „1A“";
            case HINTERGRUND_WEEKDAY -> "H1 Hintergrunddienst unter der Woche";
            case HINTERGRUND_WEEKEND -> "H2 Hintergrunddienst Wochenende";
            case RESIDENT_DEPARTMENT_08_17 -> "Assist. „2“ Stationsdienst Mo–Fr 08:00–17:00 (mehrere parallel)";
            case RESIDENT_WEEKEND_07_19 -> "Assist. „WE“ Wochenende 07:00–19:00";
        };
    }

    public static Color background(ShiftType type, Role role) {
        Role r = role != null ? role : Role.RESIDENT_DOCTOR;
        return switch (type) {
            case BACKUP_ON_CALL_WEEK -> switch (r) {
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> Color.web("#FAFAFA");
                case SENIOR_DOCTOR, NIGHT_DOCTOR -> Color.web("#CFD8DC");
                case RESIDENT_DOCTOR -> Color.web("#90CAF9");
            };
            case CHIEF_LEAD_DAY_08_17 -> switch (r) {
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> Color.web("#FAFAFA");
                default -> Color.web("#EEEEEE");
            };
            case SENIOR_DAY_08_17 -> switch (r) {
                case SENIOR_DOCTOR -> Color.web("#FFE0B2");
                default -> Color.web("#EEEEEE");
            };
            case HINTERGRUND_WEEKDAY -> Color.web("#ECEFF1");
            case HINTERGRUND_WEEKEND -> Color.web("#E0E0E0");
            case RESIDENT_DEPARTMENT_08_17 -> Color.web("#E3F2FD");
            case RESIDENT_WEEKEND_07_19 -> Color.web("#FFF3E0");
            case DAY_DUTY_07_16 -> switch (r) {
                case RESIDENT_DOCTOR -> Color.web("#BBDEFB");
                case NIGHT_DOCTOR -> Color.web("#64B5F6");
                case SENIOR_DOCTOR -> Color.web("#FFE0B2");
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> Color.web("#FAFAFA");
            };
            case LATE_DUTY_10_30_19, LATE_DUTY_WEEKEND_10_30_19 -> Color.web("#66BB6A");
            case NIGHT_DUTY_19_07, NIGHT_DUTY_WEEKEND_19_07 -> Color.web("#FFB74D");
            case DAY_DUTY_WEEKEND_07_16 -> switch (r) {
                case RESIDENT_DOCTOR -> Color.web("#FFFFFF");
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN, SENIOR_DOCTOR, NIGHT_DOCTOR -> Color.web("#A1887F");
            };
        };
    }

    public static Color background(ShiftType type) {
        return background(type, Role.RESIDENT_DOCTOR);
    }

    public static String textFillHex(ShiftType type, Role role) {
        Role r = role != null ? role : Role.RESIDENT_DOCTOR;
        return switch (type) {
            case BACKUP_ON_CALL_WEEK -> switch (r) {
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> "#212121";
                case SENIOR_DOCTOR, NIGHT_DOCTOR -> "#37474F";
                case RESIDENT_DOCTOR -> "#0D47A1";
            };
            case CHIEF_LEAD_DAY_08_17 -> switch (r) {
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> "#212121";
                default -> "#212121";
            };
            case SENIOR_DAY_08_17 -> switch (r) {
                case SENIOR_DOCTOR -> "#BF360C";
                default -> "#212121";
            };
            case HINTERGRUND_WEEKDAY -> "#1565C0";
            case HINTERGRUND_WEEKEND -> "#4E342E";
            case RESIDENT_DEPARTMENT_08_17 -> "#0D47A1";
            case RESIDENT_WEEKEND_07_19 -> "#E65100";
            case DAY_DUTY_07_16 -> switch (r) {
                case RESIDENT_DOCTOR -> "#B71C1C";
                case NIGHT_DOCTOR -> "#0D47A1";
                case SENIOR_DOCTOR -> "#BF360C";
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN -> "#212121";
            };
            case LATE_DUTY_10_30_19, LATE_DUTY_WEEKEND_10_30_19 -> "#1B5E20";
            case NIGHT_DUTY_19_07, NIGHT_DUTY_WEEKEND_19_07 -> "#4E342E";
            case DAY_DUTY_WEEKEND_07_16 -> switch (r) {
                case RESIDENT_DOCTOR -> "#B71C1C";
                case CHIEF_PHYSICIAN, LEAD_PHYSICIAN, SENIOR_DOCTOR, NIGHT_DOCTOR -> "#3E2723";
            };
        };
    }

    public static String textFillHex(ShiftType type) {
        return textFillHex(type, Role.RESIDENT_DOCTOR);
    }

    /** Zusatzrahmen PEP (z. B. Assistenzarzt-WE). */
    public static String extraBorderStyle(ShiftType type, Role role) {
        if (type == ShiftType.RESIDENT_WEEKEND_07_19 && role == Role.RESIDENT_DOCTOR) {
            return "-fx-border-color: #C62828; -fx-border-width: 1.5; -fx-border-radius: 2;";
        }
        if (type == ShiftType.CHIEF_LEAD_DAY_08_17
                && (role == Role.CHIEF_PHYSICIAN || role == Role.LEAD_PHYSICIAN)) {
            return "-fx-border-color: #212121; -fx-border-width: 1; -fx-border-radius: 2;";
        }
        if (type == ShiftType.SENIOR_DAY_08_17 && role == Role.SENIOR_DOCTOR) {
            return "-fx-border-color: #E65100; -fx-border-width: 1; -fx-border-radius: 2;";
        }
        return "";
    }

    public static Color absenceColor(AbsenceType type) {
        return switch (type) {
            case VACATION -> Color.web("#E3F2FD");
            case SICK_LEAVE -> Color.web("#FFEBEE");
            case TRAINING -> Color.web("#FFF8E1");
            case MATERNITY_LEAVE -> Color.web("#F3E5F5");
            case OVERTIME_COMPENSATION -> Color.web("#E8F5E9");
            case RESIGNATION -> Color.web("#ECEFF1");
            case OTHER -> Color.web("#E0E0E0");
        };
    }

    public static String absenceTextFillHex(AbsenceType type) {
        return switch (type) {
            case VACATION -> "#0D47A1";
            case SICK_LEAVE -> "#B71C1C";
            case TRAINING -> "#E65100";
            case MATERNITY_LEAVE -> "#6A1B9A";
            case OVERTIME_COMPENSATION -> "#1B5E20";
            case RESIGNATION -> "#37474F";
            case OTHER -> "#424242";
        };
    }

    public static Color absenceColor() {
        return absenceColor(AbsenceType.OTHER);
    }
}

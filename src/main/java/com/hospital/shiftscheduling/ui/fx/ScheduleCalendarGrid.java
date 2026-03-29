package com.hospital.shiftscheduling.ui.fx;

import com.hospital.shiftscheduling.model.Absence;
import com.hospital.shiftscheduling.model.AbsenceType;
import com.hospital.shiftscheduling.model.Assignment;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.PlanningSnapshot;
import com.hospital.shiftscheduling.model.PlanningSettings;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.rules.ResidentWeCompensatoryRules;
import com.hospital.shiftscheduling.service.PublicHolidayCalendar;
import com.hospital.shiftscheduling.model.ShiftSlot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.i18n.Messages;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Monthly-style grid: one column per day, one row per doctor (grouped by role).
 */
public final class ScheduleCalendarGrid {

    private static final double NAME_COL_WIDTH = 200;
    private static final double DAY_COL_MIN = 44;

    /** Weekday header (dark bar) */
    private static final String STYLE_HEADER_WEEKDAY = "-fx-background-color: #37474F; -fx-background-radius: 2;";
    /** Weekend column: light band (like PEP / Dienstplan) */
    private static final String STYLE_HEADER_WEEKEND_BG = "-fx-background-color: #E0E0E0; -fx-background-radius: 2;";
    private static final String STYLE_CELL_WEEKDAY = "-fx-border-color: #ddd; -fx-background-color: #FFFFFF;";
    private static final String STYLE_CELL_WEEKEND = "-fx-border-color: #ccc; -fx-background-color: #EEEEEE;";
    /** Werktag mit öffentlichem Feiertag (AR / manuell) — Abgleich mit amtlichem Kalender */
    private static final String STYLE_HEADER_HOLIDAY = "-fx-background-color: #FFD54F; -fx-background-radius: 2;";
    private static final String STYLE_CELL_HOLIDAY = "-fx-border-color: #F9A825; -fx-background-color: #FFFDE7;";

    private ScheduleCalendarGrid() {
    }

    public static GridPane build(HospitalDataset dataset, PlanningSnapshot snapshot, LocalDate viewStart, LocalDate viewEnd) {
        GridPane grid = new GridPane();
        grid.setHgap(2);
        grid.setVgap(2);
        grid.setPadding(new Insets(8));
        grid.getStyleClass().add("schedule-grid");

        ColumnConstraints nameCol = new ColumnConstraints(NAME_COL_WIDTH);
        grid.getColumnConstraints().add(nameCol);
        int dayCount = (int) ChronoUnit.DAYS.between(viewStart, viewEnd) + 1;
        for (int i = 0; i < dayCount; i++) {
            ColumnConstraints cc = new ColumnConstraints(DAY_COL_MIN, DAY_COL_MIN, 80);
            cc.setHgrow(Priority.SOMETIMES);
            grid.getColumnConstraints().add(cc);
        }

        Map<String, ShiftSlot> slotById = Map.of();
        Map<String, Map<LocalDate, List<ShiftType>>> duties = new HashMap<>();
        Map<String, Role> roleByDoctorId = dataset.getDoctors().stream()
                .collect(Collectors.toMap(Doctor::getId, Doctor::getRole, (x, y) -> x));
        if (snapshot != null && snapshot.getSchedule() != null) {
            slotById = snapshot.getSlots().stream()
                    .collect(Collectors.toMap(ShiftSlot::getId, s -> s, (a, b) -> a));
            for (Assignment a : snapshot.getSchedule().getAssignments()) {
                ShiftSlot s = slotById.get(a.getShiftSlotId());
                if (s == null) {
                    continue;
                }
                Role r = roleByDoctorId.get(a.getDoctorId());
                if (r == Role.NIGHT_DOCTOR && s.getShiftType() == ShiftType.BACKUP_ON_CALL_WEEK) {
                    continue;
                }
                if (isNightShiftType(s.getShiftType())
                        || s.getShiftType() == ShiftType.HINTERGRUND_WEEKDAY) {
                    // Nacht: Spalte = Tag des Beginns (19:00), nicht des Endes — egal wann die Schicht endet.
                    // Sa 19:00→… = Samstagsspalte, So 19:00→… = Sonntagsspalte.
                    // H1 (Mo–Fr 18:00–08:00) ebenfalls nur am Starttag, damit „9“ und H1 in einer Spalte stacken.
                    LocalDate d = s.getStart().toLocalDate();
                    if (!d.isBefore(viewStart) && !d.isAfter(viewEnd)) {
                        duties.computeIfAbsent(a.getDoctorId(), k -> new HashMap<>())
                                .computeIfAbsent(d, k -> new ArrayList<>())
                                .add(s.getShiftType());
                    }
                } else {
                    LocalDate from = s.getStart().toLocalDate();
                    LocalDate to = s.getEnd().toLocalDate();
                    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                        if (d.isBefore(viewStart) || d.isAfter(viewEnd)) {
                            continue;
                        }
                        duties.computeIfAbsent(a.getDoctorId(), k -> new HashMap<>())
                                .computeIfAbsent(d, k -> new ArrayList<>())
                                .add(s.getShiftType());
                    }
                }
            }
        }

        Map<String, Set<LocalDate>> koDaysByDoctor = computeKoDaysForView(snapshot, dataset, viewStart, viewEnd);

        List<LocalDate> days = new ArrayList<>();
        for (LocalDate d = viewStart; !d.isAfter(viewEnd); d = d.plusDays(1)) {
            days.add(d);
        }
        PlanningSettings plan = dataset.getPlanningSettings();
        Set<LocalDate> publicHolidays = PublicHolidayCalendar.effectivePublicHolidays(plan, viewStart, viewEnd);
        boolean oneFullMonth = isFullCalendarMonthRange(viewStart, viewEnd);

        int row = 0;
        if (!oneFullMonth) {
            RowConstraints titleRc = new RowConstraints(Region.USE_COMPUTED_SIZE);
            grid.getRowConstraints().add(titleRc);
            VBox titleBlock = periodTitleBlock(viewStart, viewEnd, plan);
            GridPane.setColumnSpan(titleBlock, days.size() + 1);
            grid.add(titleBlock, 0, row++);
        }

        RowConstraints headerRow = new RowConstraints(oneFullMonth ? 40 : 32);
        grid.getRowConstraints().add(headerRow);
        Label corner = header(Messages.get("calendar.corner"));
        corner.setMaxWidth(Double.MAX_VALUE);
        grid.add(corner, 0, row);
        int col = 1;
        for (LocalDate d : days) {
            VBox h = dayHeader(d, !isWeekend(d) && publicHolidays.contains(d), oneFullMonth);
            h.setMaxWidth(Double.MAX_VALUE);
            grid.add(h, col++, row);
        }
        row++;

        Map<Role, Integer> roleOrder = new EnumMap<>(Role.class);
        roleOrder.put(Role.CHIEF_PHYSICIAN, 0);
        roleOrder.put(Role.LEAD_PHYSICIAN, 1);
        roleOrder.put(Role.SENIOR_DOCTOR, 2);
        roleOrder.put(Role.NIGHT_DOCTOR, 3);
        roleOrder.put(Role.RESIDENT_DOCTOR, 4);

        List<Doctor> doctors = dataset.getDoctors().stream()
                .sorted(Comparator
                        .comparingInt((Doctor d) -> roleOrder.getOrDefault(d.getRole(), 99))
                        .thenComparing(Doctor::getFullName))
                .toList();

        Role lastRole = null;
        for (Doctor doc : doctors) {
            if (!Objects.equals(doc.getRole(), lastRole)) {
                lastRole = doc.getRole();
                RowConstraints spacer = new RowConstraints(8);
                grid.getRowConstraints().add(spacer);
                Label group = new Label(roleLabel(lastRole));
                group.setFont(Font.font(null, FontWeight.BOLD, 12));
                group.setPadding(new Insets(4, 0, 0, 0));
                GridPane.setColumnSpan(group, days.size() + 1);
                grid.add(group, 0, row);
                row++;
            }

            RowConstraints dataRow = new RowConstraints(Region.USE_COMPUTED_SIZE);
            grid.getRowConstraints().add(dataRow);

            String nameLine = doc.getFullName() + "\nFTE " + String.format(java.util.Locale.ROOT, "%.2f", doc.getFte());
            Label nameCell = new Label(nameLine);
            nameCell.setWrapText(true);
            nameCell.setPadding(new Insets(4));
            nameCell.setMaxWidth(NAME_COL_WIDTH);
            nameCell.setStyle("-fx-background-color: #f5f5f5; -fx-border-color: #ccc;");
            grid.add(nameCell, 0, row);

            col = 1;
            for (LocalDate d : days) {
                boolean weekend = isWeekend(d);
                boolean holiday = !weekend && publicHolidays.contains(d);
                VBox cell = cellForDay(doc, d, duties.getOrDefault(doc.getId(), Map.of()), dataset.getAbsences(),
                        weekend, holiday,
                        koDaysByDoctor.getOrDefault(doc.getId(), Set.of()));
                grid.add(cell, col++, row);
            }
            row++;
        }

        return grid;
    }

    private static String roleLabel(Role r) {
        return Messages.roleHeader(r);
    }

    private static Label header(String text) {
        Label l = new Label(text);
        l.setFont(Font.font(null, FontWeight.BOLD, 11));
        l.setAlignment(Pos.CENTER);
        l.setStyle("-fx-background-color: #37474F; -fx-text-fill: white; -fx-padding: 4;");
        return l;
    }

    private static boolean isNightShiftType(ShiftType t) {
        return t == ShiftType.NIGHT_DUTY_19_07 || t == ShiftType.NIGHT_DUTY_WEEKEND_19_07;
    }

    /** Reihenfolge der Chips in der Zelle (Chefarzt: 9 vor H2). */
    private static int pepTypeOrder(ShiftType t) {
        return switch (t) {
            case CHIEF_LEAD_DAY_08_17, SENIOR_DAY_08_17 -> 0;
            case HINTERGRUND_WEEKDAY -> 1;
            case HINTERGRUND_WEEKEND -> 2;
            default -> 10 + t.ordinal();
        };
    }

    private static boolean isWeekend(LocalDate d) {
        DayOfWeek w = d.getDayOfWeek();
        return w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY;
    }

    /** 1. bis letzter Tag desselben Monats — Monat steht in der UI-Leiste, hier nur Wochentag + Tageszahl. */
    private static boolean isFullCalendarMonthRange(LocalDate start, LocalDate end) {
        if (start.getDayOfMonth() != 1) {
            return false;
        }
        return end.equals(start.withDayOfMonth(start.lengthOfMonth()));
    }

    private static VBox periodTitleBlock(LocalDate viewStart, LocalDate viewEnd, PlanningSettings plan) {
        Label main = new Label(formatViewPeriodTitle(viewStart, viewEnd));
        main.setFont(Font.font(null, FontWeight.BOLD, 15));
        main.setPadding(new Insets(0, 0, 2, 4));
        VBox block = new VBox(2);
        block.getChildren().add(main);
        if (plan != null && plan.isUseAppenzellAusserrhodenHolidayCalendar()) {
            Label sub = new Label(Messages.get("calendar.period_holidays"));
            sub.setWrapText(true);
            sub.setStyle("-fx-font-size: 11px; -fx-text-fill: #555;");
            sub.setMaxWidth(Double.MAX_VALUE);
            block.getChildren().add(sub);
        }
        return block;
    }

    private static String formatViewPeriodTitle(LocalDate start, LocalDate end) {
        if (start.equals(end)) {
            return start.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Messages.LOCALE));
        }
        if (start.getYear() == end.getYear()) {
            if (start.getMonth() == end.getMonth()) {
                return start.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Messages.LOCALE)
                        + " " + start.getYear()
                        + " · " + start.getDayOfMonth() + "–" + end.getDayOfMonth();
            }
            return start.format(DateTimeFormatter.ofPattern("d MMMM", Messages.LOCALE))
                    + " – " + end.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Messages.LOCALE));
        }
        return start.format(DateTimeFormatter.ofPattern("d MMM yyyy", Messages.LOCALE))
                + " – " + end.format(DateTimeFormatter.ofPattern("d MMM yyyy", Messages.LOCALE));
    }

    /**
     * Kopf: Wochentag + Tageszahl; bei ganzem Monat ohne Monatskürzel (Monat in der Toolbar).
     */
    private static VBox dayHeader(LocalDate d, boolean publicHolidayWeekday, boolean compactMonthStrip) {
        DayOfWeek dow = d.getDayOfWeek();
        boolean weekend = isWeekend(d);
        String dowStr = dow.getDisplayName(TextStyle.SHORT, Messages.LOCALE);

        Label line1 = new Label(dowStr);
        line1.setFont(Font.font(null, FontWeight.BOLD, compactMonthStrip ? 11 : 10));

        String dayText = compactMonthStrip ? String.valueOf(d.getDayOfMonth())
                : d.getDayOfMonth() + "\n" + d.getMonth().name().substring(0, 3);
        Label line2 = new Label(dayText);
        line2.setFont(Font.font(null, FontWeight.BOLD, compactMonthStrip ? 13 : 11));
        line2.setAlignment(Pos.CENTER);

        VBox v = new VBox(2);
        v.getChildren().addAll(line1, line2);
        if (publicHolidayWeekday) {
            Label hol = new Label(Messages.get("calendar.feiertag_kurz"));
            hol.setFont(Font.font(null, FontWeight.BOLD, 8));
            hol.setStyle("-fx-text-fill: #5D4037;");
            v.getChildren().add(hol);
        }
        v.setAlignment(Pos.CENTER);
        v.setPadding(new Insets(4, 2, 4, 2));

        if (weekend) {
            v.setStyle(STYLE_HEADER_WEEKEND_BG);
            line2.setStyle("-fx-text-fill: #37474F;");
            if (dow == DayOfWeek.SATURDAY) {
                line1.setStyle("-fx-text-fill: #2E7D32;");
            } else {
                line1.setStyle("-fx-text-fill: #C62828;");
            }
        } else if (publicHolidayWeekday) {
            v.setStyle(STYLE_HEADER_HOLIDAY);
            line1.setStyle("-fx-text-fill: #4E342E;");
            line2.setStyle("-fx-text-fill: #4E342E;");
        } else {
            v.setStyle(STYLE_HEADER_WEEKDAY);
            line1.setStyle("-fx-text-fill: white;");
            line2.setStyle("-fx-text-fill: white;");
        }
        return v;
    }

    /**
     * Ko-Tage (Assist.-WE) nur zur Anzeige — gleiche Regeln wie Planung; Schnitt mit sichtbarem Monat.
     */
    private static Map<String, Set<LocalDate>> computeKoDaysForView(PlanningSnapshot snapshot,
                                                                    HospitalDataset dataset,
                                                                    LocalDate viewStart,
                                                                    LocalDate viewEnd) {
        Map<String, Set<LocalDate>> map = new HashMap<>();
        if (snapshot == null || snapshot.getSchedule() == null) {
            return map;
        }
        var sch = snapshot.getSchedule();
        LocalDate pStart = sch.getPeriodStart();
        LocalDate pEnd = sch.getPeriodEnd();
        if (pStart == null || pEnd == null) {
            return map;
        }
        List<Doctor> roster = dataset.getDoctors();
        Map<String, ShiftSlot> sid = snapshot.getSlots().stream()
                .collect(Collectors.toMap(ShiftSlot::getId, s -> s, (a, b) -> a));
        List<Assignment> assignments = sch.getAssignments();
        for (Doctor doc : roster) {
            if (doc.getRole() != Role.RESIDENT_DOCTOR || !doc.isActive()) {
                continue;
            }
            if (ResidentWeCompensatoryRules.isSoleResidentInSharedDepartments(doc, roster)) {
                continue;
            }
            for (Assignment a : assignments) {
                if (!a.getDoctorId().equals(doc.getId())) {
                    continue;
                }
                ShiftSlot s = sid.get(a.getShiftSlotId());
                if (s == null || s.getShiftType() != ShiftType.RESIDENT_WEEKEND_07_19) {
                    continue;
                }
                LocalDate weDay = s.getStart().toLocalDate();
                List<LocalDate> cand = ResidentWeCompensatoryRules.compensatoryWeekdayCandidates(weDay, pStart, pEnd);
                if (cand.isEmpty()) {
                    continue;
                }
                LocalDate ko = ResidentWeCompensatoryRules.pickCompensatoryWeekday(doc, weDay, cand, assignments,
                        sid, doc.getId(), roster);
                if (!ko.isBefore(viewStart) && !ko.isAfter(viewEnd)) {
                    map.computeIfAbsent(doc.getId(), k -> new HashSet<>()).add(ko);
                }
            }
        }
        return map;
    }

    private static VBox cellForDay(Doctor doc, LocalDate day,
                                   Map<LocalDate, List<ShiftType>> doctorDuties,
                                   List<Absence> absences,
                                   boolean weekendColumn,
                                   boolean publicHolidayWeekday,
                                   Set<LocalDate> koDaysThisDoctor) {
        VBox box = new VBox(2);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(2));
        box.setMinHeight(40);
        if (weekendColumn) {
            box.setStyle(STYLE_CELL_WEEKEND);
        } else if (publicHolidayWeekday) {
            box.setStyle(STYLE_CELL_HOLIDAY);
        } else {
            box.setStyle(STYLE_CELL_WEEKDAY);
        }

        Absence.firstOverlapping(doc.getId(), day, absences).ifPresent(a -> {
            AbsenceType at = a.getType();
            Label ab = new Label(at.shortLabel());
            ab.setFont(Font.font(10));
            ab.setStyle("-fx-background-color: " + toHex(ShiftVisuals.absenceColor(at))
                    + "; -fx-text-fill: " + ShiftVisuals.absenceTextFillHex(at)
                    + "; -fx-padding: 2 4; -fx-font-weight: bold; -fx-background-radius: 3;");
            Tooltip.install(ab, new Tooltip(at.description()));
            box.getChildren().add(ab);
        });

        List<ShiftType> types = new ArrayList<>(doctorDuties.getOrDefault(day, List.of()));
        Role role = doc.getRole();
        boolean stackDayWithH1 = types.contains(ShiftType.HINTERGRUND_WEEKDAY)
                && (((role == Role.CHIEF_PHYSICIAN || role == Role.LEAD_PHYSICIAN)
                        && types.contains(ShiftType.CHIEF_LEAD_DAY_08_17))
                        || (role == Role.SENIOR_DOCTOR
                                && types.contains(ShiftType.SENIOR_DAY_08_17)));
        if (stackDayWithH1) {
            types.remove(ShiftType.HINTERGRUND_WEEKDAY);
        }
        types.sort(Comparator.comparingInt(ScheduleCalendarGrid::pepTypeOrder));
        for (ShiftType t : types) {
            if (stackDayWithH1 && (t == ShiftType.CHIEF_LEAD_DAY_08_17 || t == ShiftType.SENIOR_DAY_08_17)) {
                String pep = ShiftVisuals.shortCode(t, role);
                String bg = toHex(ShiftVisuals.background(t, role));
                String fill = ShiftVisuals.textFillHex(t, role);
                String border = ShiftVisuals.extraBorderStyle(t, role);
                /* Eine Zeile „9 / H1“ — schmale Spalten schneiden sonst „9…“ ab (zwei Labels). */
                Label combined = new Label(pep + " / H1");
                combined.setFont(Font.font(9));
                combined.setWrapText(false);
                combined.setMaxWidth(Double.MAX_VALUE);
                combined.setAlignment(Pos.CENTER);
                combined.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: " + fill
                        + "; -fx-padding: 3 3; -fx-font-weight: bold; " + border
                        + "-fx-background-radius: 3;");
                box.getChildren().add(combined);
                continue;
            }
            String pep = ShiftVisuals.shortCode(t, role);
            String bg = toHex(ShiftVisuals.background(t, role));
            String fill = ShiftVisuals.textFillHex(t, role);
            String border = ShiftVisuals.extraBorderStyle(t, role);
            Label code = new Label(pep);
            code.setFont(Font.font(10));
            code.setStyle("-fx-background-color: " + bg
                    + "; -fx-text-fill: " + fill
                    + "; -fx-padding: 2 4; -fx-font-weight: bold; " + border);
            box.getChildren().add(code);
        }

        if (box.getChildren().isEmpty()) {
            if (doc.getRole() == Role.RESIDENT_DOCTOR && koDaysThisDoctor != null && koDaysThisDoctor.contains(day)) {
                Label ko = new Label(ResidentWeCompensatoryRules.COMPENSATORY_DAY_LABEL);
                ko.setFont(Font.font(9));
                ko.setStyle("-fx-text-fill: #0D47A1; -fx-font-weight: bold;");
                box.getChildren().add(ko);
            } else {
                Label empty = new Label("·");
                empty.setOpacity(0.3);
                box.getChildren().add(empty);
            }
        }

        GridPane.setHalignment(box, HPos.CENTER);
        return box;
    }

    private static String toHex(javafx.scene.paint.Color c) {
        return String.format("#%02X%02X%02X",
                (int) (c.getRed() * 255),
                (int) (c.getGreen() * 255),
                (int) (c.getBlue() * 255));
    }
}

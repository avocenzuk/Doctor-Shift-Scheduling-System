package com.hospital.shiftscheduling.ui.fx;

import com.hospital.shiftscheduling.model.AbsenceType;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.PlanningSnapshot;
import com.hospital.shiftscheduling.model.ShiftType;
import com.hospital.shiftscheduling.report.ReportService;
import com.hospital.shiftscheduling.i18n.Messages;
import com.hospital.shiftscheduling.service.DataStorageService;
import com.hospital.shiftscheduling.service.SchedulerService;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

/**
 * JavaFX desktop UI: calendar grid, legend, planning and reports.
 */
public class FxApplication extends Application {

    private final DataStorageService storage = new DataStorageService();
    private HospitalDataset dataset;
    private PlanningSnapshot snapshot;
    private ScrollPane gridScroll;
    private Label statusLabel;
    /** Angezeigter Kalendermonat (eine Seite = ein Monat). */
    private YearMonth viewMonth = YearMonth.now();
    private Label monthTitleLabel;
    private Label calendarContextLabel;
    private Button monthPrevButton;
    private Button monthNextButton;

    @Override
    public void start(Stage stage) throws IOException {
        dataset = storage.loadDataset();
        snapshot = storage.loadSnapshot();
        viewMonth = deriveInitialViewMonth();

        BorderPane root = new BorderPane();
        MenuBar menuBar = buildMenuBar(stage);
        root.setTop(menuBar);

        gridScroll = new ScrollPane();
        gridScroll.setFitToWidth(true);
        gridScroll.setPannable(true);
        VBox.setVgrow(gridScroll, Priority.ALWAYS);

        statusLabel = new Label();
        statusLabel.setPadding(new Insets(4, 8, 8, 8));

        VBox center = new VBox(8);
        center.getChildren().addAll(buildMonthNavigationBar(), gridScroll, buildPepLegend(), statusLabel);
        root.setCenter(center);

        refreshGrid();

        Scene scene = new Scene(root, 1100, 700);
        stage.setTitle(Messages.get("fx.title"));
        stage.setScene(scene);
        stage.setMinWidth(800);
        stage.setMinHeight(500);
        stage.show();
    }

    private MenuBar buildMenuBar(Stage stage) {
        Menu file = new Menu(Messages.get("fx.menu.file"));
        MenuItem reload = new MenuItem(Messages.get("fx.menu.reload"));
        reload.setOnAction(e -> {
            try {
                dataset = storage.loadDataset();
                snapshot = storage.loadSnapshot();
                viewMonth = deriveInitialViewMonth();
                refreshGrid();
                setStatus(Messages.get("fx.status.reloaded"));
            } catch (IOException ex) {
                error(ex);
            }
        });
        MenuItem exit = new MenuItem(Messages.get("fx.menu.exit"));
        exit.setOnAction(e -> stage.close());
        file.getItems().addAll(reload, new SeparatorMenuItem(), exit);

        Menu planning = new Menu(Messages.get("fx.menu.planning"));
        MenuItem generate = new MenuItem(Messages.get("fx.menu.generate"));
        generate.setOnAction(e -> showGenerateDialog());
        planning.getItems().add(generate);

        Menu data = new Menu(Messages.get("fx.menu.data"));
        MenuItem manage = new MenuItem(Messages.get("fx.menu.manage"));
        manage.setOnAction(e -> HospitalDataEditor.show(stage, dataset, storage, this::refreshGrid));
        data.getItems().add(manage);

        Menu reports = new Menu(Messages.get("fx.menu.reports"));
        MenuItem overview = new MenuItem(Messages.get("fx.menu.report.overview"));
        overview.setOnAction(e -> showReport(ReportService.formatScheduleOverview(snapshot, dataset.getDoctors())));
        MenuItem stats = new MenuItem(Messages.get("fx.menu.report.stats"));
        stats.setOnAction(e -> showReport(ReportService.formatDoctorStatistics(snapshot, dataset.getDoctors())));
        MenuItem violations = new MenuItem(Messages.get("fx.menu.report.violations"));
        violations.setOnAction(e -> showReport(ReportService.formatViolations(snapshot, dataset.getDoctors(),
                dataset.getAbsences(), dataset.getPlanningSettings())));
        MenuItem compensatory = new MenuItem(
                Messages.get("fx.menu.report.compensatory", ReportService.COMPENSATORY_DAY_LABEL));
        compensatory.setOnAction(e -> showReport(
                ReportService.formatCompensatoryDaySuggestionsAfterWeekendWe(snapshot, dataset.getDoctors())));
        reports.getItems().addAll(overview, stats, violations, compensatory);

        Menu help = new Menu(Messages.get("fx.menu.help"));
        MenuItem about = new MenuItem(Messages.get("fx.menu.about"));
        about.setOnAction(e -> new Alert(Alert.AlertType.INFORMATION,
                Messages.get("fx.about.text"))
                .showAndWait());
        help.getItems().add(about);

        MenuBar bar = new MenuBar(file, data, planning, reports, help);
        return bar;
    }

    private void showGenerateDialog() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(Messages.get("fx.dialog.generate.title"));

        DatePicker start = new DatePicker(defaultStart());
        DatePicker end = new DatePicker(defaultEnd());

        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(8);
        form.setPadding(new Insets(16));
        form.add(new Label(Messages.get("fx.dialog.generate.start")), 0, 0);
        form.add(start, 1, 0);
        form.add(new Label(Messages.get("fx.dialog.generate.end")), 0, 1);
        form.add(end, 1, 1);

        Button run = new Button(Messages.get("fx.dialog.generate.run"));
        run.setDefaultButton(true);
        run.setOnAction(ev -> {
            LocalDate s = start.getValue();
            LocalDate en = end.getValue();
            if (s == null || en == null) {
                new Alert(Alert.AlertType.WARNING, Messages.get("fx.dialog.generate.warn_dates")).showAndWait();
                return;
            }
            if (en.isBefore(s)) {
                new Alert(Alert.AlertType.WARNING, Messages.get("fx.dialog.generate.warn_order")).showAndWait();
                return;
            }
            try {
                var result = SchedulerService.buildSchedule(s, en, dataset);
                snapshot = new PlanningSnapshot(result.getSchedule(), result.getSlots(), result.getConflicts());
                storage.saveSnapshot(snapshot);
                viewMonth = YearMonth.from(s);
                refreshGrid();
                setStatus(Messages.get("fx.dialog.generate.status",
                        result.getSchedule().getAssignments().size(),
                        result.getConflicts().size()));
                dialog.close();
            } catch (Exception ex) {
                error(ex);
            }
        });

        Button cancel = new Button(Messages.get("fx.dialog.cancel"));
        cancel.setCancelButton(true);
        cancel.setOnAction(ev -> dialog.close());

        HBox buttons = new HBox(8, run, cancel);
        buttons.setPadding(new Insets(0, 16, 16, 16));

        VBox box = new VBox(form, buttons);
        dialog.setScene(new Scene(box));
        dialog.showAndWait();
    }

    private LocalDate defaultStart() {
        if (snapshot != null && snapshot.getSchedule() != null && snapshot.getSchedule().getPeriodStart() != null) {
            return snapshot.getSchedule().getPeriodStart();
        }
        return YearMonth.now().atDay(1);
    }

    private LocalDate defaultEnd() {
        if (snapshot != null && snapshot.getSchedule() != null && snapshot.getSchedule().getPeriodEnd() != null) {
            return snapshot.getSchedule().getPeriodEnd();
        }
        return YearMonth.now().atEndOfMonth();
    }

    private YearMonth deriveInitialViewMonth() {
        if (snapshot != null && snapshot.getSchedule() != null
                && snapshot.getSchedule().getPeriodStart() != null) {
            return YearMonth.from(snapshot.getSchedule().getPeriodStart());
        }
        return YearMonth.now();
    }

    private void clampViewMonthToPlannedPeriod() {
        if (snapshot == null || snapshot.getSchedule() == null
                || snapshot.getSchedule().getPeriodStart() == null
                || snapshot.getSchedule().getPeriodEnd() == null) {
            return;
        }
        LocalDate ps = snapshot.getSchedule().getPeriodStart();
        LocalDate pe = snapshot.getSchedule().getPeriodEnd();
        YearMonth minYm = YearMonth.from(ps);
        YearMonth maxYm = YearMonth.from(pe);
        if (viewMonth.isBefore(minYm)) {
            viewMonth = minYm;
        }
        if (viewMonth.isAfter(maxYm)) {
            viewMonth = maxYm;
        }
    }

    private void updateMonthNavButtons() {
        if (monthPrevButton == null || monthNextButton == null) {
            return;
        }
        monthPrevButton.setDisable(false);
        monthNextButton.setDisable(false);
        if (snapshot == null || snapshot.getSchedule() == null
                || snapshot.getSchedule().getPeriodStart() == null
                || snapshot.getSchedule().getPeriodEnd() == null) {
            return;
        }
        YearMonth minYm = YearMonth.from(snapshot.getSchedule().getPeriodStart());
        YearMonth maxYm = YearMonth.from(snapshot.getSchedule().getPeriodEnd());
        monthPrevButton.setDisable(viewMonth.equals(minYm));
        monthNextButton.setDisable(viewMonth.equals(maxYm));
    }

    private Region buildMonthNavigationBar() {
        monthPrevButton = new Button("◀");
        monthPrevButton.setOnAction(e -> {
            viewMonth = viewMonth.minusMonths(1);
            clampViewMonthToPlannedPeriod();
            refreshGrid();
        });
        monthTitleLabel = new Label();
        monthTitleLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        monthNextButton = new Button("▶");
        monthNextButton.setOnAction(e -> {
            viewMonth = viewMonth.plusMonths(1);
            clampViewMonthToPlannedPeriod();
            refreshGrid();
        });
        Button currentMonthBtn = new Button(Messages.get("fx.month.current"));
        currentMonthBtn.setOnAction(e -> {
            viewMonth = YearMonth.now();
            clampViewMonthToPlannedPeriod();
            refreshGrid();
        });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(10, monthPrevButton, monthTitleLabel, monthNextButton, currentMonthBtn, spacer);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(4, 8, 0, 8));

        calendarContextLabel = new Label();
        calendarContextLabel.setWrapText(true);
        calendarContextLabel.setMaxWidth(Double.MAX_VALUE);
        calendarContextLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #555;");
        calendarContextLabel.setPadding(new Insets(0, 8, 2, 8));

        return new VBox(4, row, calendarContextLabel);
    }

    private void refreshGrid() {
        clampViewMonthToPlannedPeriod();
        if (monthTitleLabel != null) {
            monthTitleLabel.setText(viewMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Messages.LOCALE)));
        }
        if (calendarContextLabel != null) {
            if (snapshot != null && snapshot.getSchedule() != null
                    && snapshot.getSchedule().getPeriodStart() != null
                    && snapshot.getSchedule().getPeriodEnd() != null) {
                LocalDate ps = snapshot.getSchedule().getPeriodStart();
                LocalDate pe = snapshot.getSchedule().getPeriodEnd();
                DateTimeFormatter df = DateTimeFormatter.ofPattern("d MMM yyyy", Messages.LOCALE);
                String ph = dataset.getPlanningSettings().isUseAppenzellAusserrhodenHolidayCalendar()
                        ? Messages.get("fx.context.holidays_ar")
                        : Messages.get("fx.context.holidays_manual");
                calendarContextLabel.setText(
                        Messages.get("fx.context.planned", ps.format(df), pe.format(df), ph));
            } else {
                calendarContextLabel.setText(Messages.get("fx.context.no_schedule"));
            }
        }
        updateMonthNavButtons();

        LocalDate start = viewMonth.atDay(1);
        LocalDate end = viewMonth.atEndOfMonth();
        GridPane grid = ScheduleCalendarGrid.build(dataset, snapshot, start, end);
        gridScroll.setContent(grid);
    }

    /** Legende wie PEP-Dienstplan: einklappbar ({@link TitledPane}), Kürzel je Rolle. */
    private Region buildPepLegend() {
        Label hint = new Label(Messages.get("fx.legend.hint"));
        hint.setWrapText(true);
        hint.setStyle("-fx-font-size: 11px; -fx-text-fill: #444;");
        hint.setMaxWidth(Double.MAX_VALUE);
        FlowPane flow = new FlowPane(12, 8);
        flow.setPrefWrapLength(900);
        flow.getChildren().add(new Label(Messages.get("fx.legend.shift_types")));
        for (ShiftType t : ShiftType.values()) {
            Label chip = new Label(ShiftVisuals.shortCode(t) + " — " + ShiftVisuals.description(t));
            chip.setStyle("-fx-background-color: " + toHex(ShiftVisuals.background(t))
                    + "; -fx-text-fill: " + ShiftVisuals.textFillHex(t)
                    + "; -fx-padding: 4 8; -fx-font-size: 11px;");
            flow.getChildren().add(chip);
        }
        flow.getChildren().add(new Label(Messages.get("fx.legend.absence_prefix")));
        for (AbsenceType at : AbsenceType.values()) {
            Label chip = new Label(at.shortLabel() + " — " + at.description());
            chip.setStyle("-fx-background-color: " + toHex(ShiftVisuals.absenceColor(at))
                    + "; -fx-text-fill: " + ShiftVisuals.absenceTextFillHex(at)
                    + "; -fx-padding: 4 8; -fx-font-size: 11px; -fx-font-weight: bold;");
            flow.getChildren().add(chip);
        }
        Label weekend = new Label(Messages.get("fx.legend.weekend_style"));
        weekend.setStyle("-fx-font-size: 11px; -fx-text-fill: #555;");
        flow.getChildren().add(weekend);

        VBox legendBody = new VBox(8);
        legendBody.setPadding(new Insets(0, 0, 4, 0));
        legendBody.getChildren().addAll(hint, flow);

        TitledPane pane = new TitledPane(Messages.get("fx.legend.title"), legendBody);
        pane.setCollapsible(true);
        pane.setExpanded(false);
        pane.setMaxWidth(Double.MAX_VALUE);

        VBox root = new VBox(pane);
        root.setPadding(new Insets(4, 8, 0, 8));
        return root;
    }

    private static String toHex(javafx.scene.paint.Color c) {
        return String.format("#%02X%02X%02X",
                (int) (c.getRed() * 255),
                (int) (c.getGreen() * 255),
                (int) (c.getBlue() * 255));
    }

    private void showReport(String text) {
        if (text == null || text.isBlank()) {
            new Alert(Alert.AlertType.INFORMATION, Messages.get("fx.report.empty")).showAndWait();
            return;
        }
        Stage w = new Stage();
        w.setTitle(Messages.get("fx.report.title"));
        TextArea ta = new TextArea(text);
        ta.setEditable(false);
        ta.setWrapText(true);
        BorderPane p = new BorderPane(ta);
        p.setPadding(new Insets(8));
        w.setScene(new Scene(p, 640, 480));
        w.show();
    }

    private void setStatus(String s) {
        statusLabel.setText(s);
    }

    private void error(Throwable ex) {
        Alert a = new Alert(Alert.AlertType.ERROR, ex.getMessage(), ButtonType.OK);
        a.setHeaderText(Messages.get("fx.error.title"));
        a.showAndWait();
        ex.printStackTrace();
    }
}

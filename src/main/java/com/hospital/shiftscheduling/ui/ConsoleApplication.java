package com.hospital.shiftscheduling.ui;

import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.PlanningSnapshot;
import com.hospital.shiftscheduling.i18n.Messages;
import com.hospital.shiftscheduling.report.ReportService;
import com.hospital.shiftscheduling.service.DataStorageService;
import com.hospital.shiftscheduling.service.SchedulerService;
import com.hospital.shiftscheduling.service.SchedulerService.SchedulingResult;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

/**
 * Console menu: data, schedule generation, reports (alternative to JavaFX UI).
 */
public final class ConsoleApplication {

    private final Scanner scanner = new Scanner(System.in);
    private final DataStorageService storage = new DataStorageService();
    private HospitalDataset dataset;
    private PlanningSnapshot lastSnapshot;

    public void run() throws IOException {
        dataset = storage.loadDataset();
        lastSnapshot = storage.loadSnapshot();
        System.out.println(Messages.get("console.title"));
        System.out.println(Messages.get("console.data_dir", storage.getDataDirectory().toAbsolutePath()));
        boolean exit = false;
        while (!exit) {
            printMenu();
            String line = scanner.nextLine().trim();
            switch (line) {
                case "1" -> listDoctors();
                case "2" -> reloadDataset();
                case "3" -> generateSchedule();
                case "4" -> showReports();
                case "5" -> showSettings();
                case "0" -> exit = true;
                default -> System.out.println(Messages.get("console.unknown"));
            }
        }
        System.out.println(Messages.get("console.bye"));
    }

    private void printMenu() {
        System.out.println();
        System.out.println(Messages.get("console.menu.1"));
        System.out.println(Messages.get("console.menu.2"));
        System.out.println(Messages.get("console.menu.3"));
        System.out.println(Messages.get("console.menu.4"));
        System.out.println(Messages.get("console.menu.5"));
        System.out.println(Messages.get("console.menu.0"));
        System.out.print(Messages.get("console.prompt"));
    }

    private void listDoctors() {
        System.out.println(Messages.get("console.doctors_header"));
        for (Doctor d : dataset.getDoctors()) {
            System.out.printf(Messages.get("console.doctor_line") + "%n",
                    d.getId(), d.getFullName(), Messages.role(d.getRole()), d.getFte(), d.isActive());
        }
    }

    private void reloadDataset() throws IOException {
        dataset = storage.loadDataset();
        lastSnapshot = storage.loadSnapshot();
        System.out.println(Messages.get("console.reloaded"));
    }

    private void generateSchedule() throws IOException {
        System.out.print(Messages.get("console.period_start"));
        LocalDate start = readDate();
        System.out.print(Messages.get("console.period_end"));
        LocalDate end = readDate();
        if (end.isBefore(start)) {
            System.out.println(Messages.get("console.end_before_start"));
            return;
        }
        SchedulingResult result = SchedulerService.buildSchedule(start, end, dataset);
        lastSnapshot = new PlanningSnapshot(result.getSchedule(), result.getSlots(), result.getConflicts());
        storage.saveSnapshot(lastSnapshot);
        System.out.println(Messages.get("console.plan_done",
                result.getSlots().size(),
                result.getSchedule().getAssignments().size(),
                result.getConflicts().size()));
    }

    private LocalDate readDate() {
        for (;;) {
            try {
                return LocalDate.parse(scanner.nextLine().trim());
            } catch (DateTimeParseException e) {
                System.out.print(Messages.get("console.date_retry"));
            }
        }
    }

    private void showReports() {
        if (lastSnapshot == null) {
            System.out.println(Messages.get("console.run_planning_first"));
            return;
        }
        System.out.println("=== " + Messages.get("console.section.overview") + " ===");
        System.out.println(ReportService.formatScheduleOverview(lastSnapshot, dataset.getDoctors()));
        System.out.println("=== " + Messages.get("console.section.stats") + " ===");
        System.out.println(ReportService.formatDoctorStatistics(lastSnapshot, dataset.getDoctors()));
        System.out.println("=== " + Messages.get("console.section.constraints") + " ===");
        System.out.println(ReportService.formatViolations(lastSnapshot, dataset.getDoctors(),
                dataset.getAbsences(), dataset.getPlanningSettings()));
        System.out.println("=== " + Messages.get("console.section.compensatory", ReportService.COMPENSATORY_DAY_LABEL)
                + " ===");
        System.out.println(ReportService.formatCompensatoryDaySuggestionsAfterWeekendWe(lastSnapshot,
                dataset.getDoctors()));
    }

    private void showSettings() {
        var s = dataset.getPlanningSettings();
        System.out.println(Messages.get("console.settings.rest", s.getMinRestHoursBetweenDuties()));
        System.out.println(Messages.get("console.settings.max_week", s.getMaxWeeklyWorkingHours()));
        System.out.println(Messages.get("console.settings.max_consec", s.getMaxConsecutiveDutyDays()));
        System.out.println(Messages.get("console.settings.no_consec_backup", s.isProhibitConsecutiveBackupWeeks()));
        System.out.println(Messages.get("console.settings.backup_hours", s.getBackupEquivalentWeeklyHours()));
        System.out.println(Messages.get("console.settings.gen_hintergrund", s.isGenerateWeeklyBackupSlots()));
    }
}

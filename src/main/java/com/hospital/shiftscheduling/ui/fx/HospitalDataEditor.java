package com.hospital.shiftscheduling.ui.fx;

import com.hospital.shiftscheduling.model.Absence;
import com.hospital.shiftscheduling.model.AbsenceType;
import com.hospital.shiftscheduling.model.Department;
import com.hospital.shiftscheduling.model.Doctor;
import com.hospital.shiftscheduling.model.FteRules;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.NightShiftPreference;
import com.hospital.shiftscheduling.model.Role;
import com.hospital.shiftscheduling.i18n.Messages;
import com.hospital.shiftscheduling.service.DataStorageService;
import com.hospital.shiftscheduling.service.DoctorDefaults;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Editors for doctors (name, FTE) and absences (vacation, sick leave, training, resignation).
 */
public final class HospitalDataEditor {

    private HospitalDataEditor() {
    }

    public static void show(Stage owner, HospitalDataset dataset, DataStorageService storage, Runnable onSaved) {
        Stage w = new Stage();
        w.initOwner(owner);
        w.initModality(Modality.WINDOW_MODAL);
        w.setTitle(Messages.get("editor.window.title"));

        TabPane tabs = new TabPane();
        tabs.getTabs().add(doctorsTab(dataset, storage, onSaved, w));
        tabs.getTabs().add(absencesTab(dataset, storage, onSaved, w));

        VBox root = new VBox(tabs);
        w.setScene(new Scene(root, 720, 480));
        w.show();
    }

    private static Tab doctorsTab(HospitalDataset dataset, DataStorageService storage, Runnable onSaved, Stage w) {
        ObservableList<Doctor> items = FXCollections.observableArrayList(dataset.getDoctors());

        TableView<Doctor> table = new TableView<>(items);
        TableColumn<Doctor, String> colFirst = new TableColumn<>(Messages.get("editor.col.first"));
        colFirst.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getFirstName()));
        TableColumn<Doctor, String> colLast = new TableColumn<>(Messages.get("editor.col.last"));
        colLast.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getLastName()));
        TableColumn<Doctor, Role> colRole = new TableColumn<>(Messages.get("editor.col.role"));
        colRole.setCellValueFactory(new PropertyValueFactory<>("role"));
        colRole.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Role item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : Messages.role(item));
            }
        });
        TableColumn<Doctor, Double> colFte = new TableColumn<>(Messages.get("editor.col.fte"));
        colFte.setCellValueFactory(new PropertyValueFactory<>("fte"));
        TableColumn<Doctor, String> colDays = new TableColumn<>(Messages.get("editor.col.prefdays"));
        colDays.setPrefWidth(160);
        colDays.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(formatPreferredDaysBrief(c.getValue())));
        TableColumn<Doctor, String> colActiveStr = new TableColumn<>(Messages.get("editor.col.active"));
        colActiveStr.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().isActive()
                        ? Messages.get("active.yes") : Messages.get("active.no")));
        TableColumn<Doctor, String> colPrimaryDept = new TableColumn<>(Messages.get("editor.col.primary"));
        colPrimaryDept.setPrefWidth(140);
        colPrimaryDept.setCellValueFactory(c -> {
            String id = c.getValue().getEffectivePrimaryDepartmentId();
            if (id == null || id.isBlank()) {
                return new javafx.beans.property.SimpleStringProperty("—");
            }
            String label = dataset.getDepartments().stream()
                    .filter(dep -> dep.getId().equals(id))
                    .map(Department::getName)
                    .findFirst()
                    .orElse(id);
            return new javafx.beans.property.SimpleStringProperty(label);
        });
        table.getColumns().addAll(colFirst, colLast, colRole, colFte, colPrimaryDept, colDays, colActiveStr);

        Button add = new Button(Messages.get("editor.btn.add_doctor"));
        add.setOnAction(e -> editDoctorDialog(w, dataset, null, d -> {
            dataset.getDoctors().add(d);
            items.add(d);
            persist(storage, dataset, onSaved);
        }));

        Button edit = new Button(Messages.get("editor.btn.edit"));
        edit.setOnAction(e -> {
            Doctor sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                return;
            }
            editDoctorDialog(w, dataset, sel, d -> {
                items.set(items.indexOf(sel), d);
                persist(storage, dataset, onSaved);
            });
        });

        Button remove = new Button(Messages.get("editor.btn.remove"));
        remove.setOnAction(e -> {
            Doctor sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                return;
            }
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    Messages.get("editor.confirm.remove_doctor", sel.getFullName()),
                    ButtonType.OK, ButtonType.CANCEL);
            Optional<ButtonType> r = confirm.showAndWait();
            if (r.isPresent() && r.get() == ButtonType.OK) {
                dataset.getDoctors().remove(sel);
                items.remove(sel);
                dataset.getAbsences().removeIf(a -> a.getDoctorId().equals(sel.getId()));
                persist(storage, dataset, onSaved);
            }
        });

        Button save = new Button(Messages.get("editor.btn.save"));
        save.setOnAction(e -> persist(storage, dataset, onSaved));

        HBox buttons = new HBox(8, add, edit, remove, save);
        buttons.setPadding(new Insets(8));

        VBox content = new VBox(8, table, buttons);
        VBox.setVgrow(table, javafx.scene.layout.Priority.ALWAYS);
        Tab tab = new Tab(Messages.get("editor.tab.doctors"), content);
        tab.setClosable(false);
        return tab;
    }

    private static void editDoctorDialog(Stage owner, HospitalDataset dataset, Doctor existing,
                                         java.util.function.Consumer<Doctor> onDone) {
        Stage d = new Stage();
        d.initOwner(owner);
        d.initModality(Modality.WINDOW_MODAL);
        d.setTitle(existing == null ? Messages.get("editor.dialog.new_doctor") : Messages.get("editor.dialog.edit_doctor"));

        TextField first = new TextField(existing != null ? existing.getFirstName() : "");
        TextField last = new TextField(existing != null ? existing.getLastName() : "");
        ComboBox<Role> role = new ComboBox<>(FXCollections.observableArrayList(Role.values()));
        role.getSelectionModel().select(existing != null ? existing.getRole() : Role.RESIDENT_DOCTOR);
        role.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Role item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : Messages.role(item));
            }
        });
        role.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Role item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : Messages.role(item));
            }
        });
        TextField fte = new TextField(existing != null ? String.valueOf(existing.getFte()) : "1.0");
        String activeYes = Messages.get("active.yes");
        String activeNo = Messages.get("active.no");
        ComboBox<String> active = new ComboBox<>(FXCollections.observableArrayList(activeYes, activeNo));
        active.getSelectionModel().select(existing == null || existing.isActive() ? activeYes : activeNo);

        ComboBox<NightShiftPreference> nightPref = new ComboBox<>(
                FXCollections.observableArrayList(NightShiftPreference.values()));
        nightPref.getSelectionModel().select(
                existing != null ? existing.getNightShiftPreference() : NightShiftPreference.NONE);
        nightPref.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(NightShiftPreference item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : Messages.nightPreference(item));
            }
        });
        nightPref.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(NightShiftPreference item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : Messages.nightPreference(item));
            }
        });

        Label primaryDeptLabel = new Label(Messages.get("editor.label.primary"));
        ComboBox<Department> primaryDeptCombo = new ComboBox<>(
                FXCollections.observableArrayList(dataset.getDepartments()));
        primaryDeptCombo.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Department item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName() + " (" + item.getId() + ")");
            }
        });
        primaryDeptCombo.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Department item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName() + " (" + item.getId() + ")");
            }
        });
        if (existing != null) {
            String pid = existing.getEffectivePrimaryDepartmentId();
            if (pid != null) {
                dataset.getDepartments().stream()
                        .filter(dep -> dep.getId().equals(pid))
                        .findFirst()
                        .ifPresent(primaryDeptCombo.getSelectionModel()::select);
            }
        } else if (!dataset.getDepartments().isEmpty()) {
            primaryDeptCombo.getSelectionModel().selectFirst();
        }

        Runnable refreshPrimaryDeptRow = () -> {
            boolean res = role.getSelectionModel().getSelectedItem() == Role.RESIDENT_DOCTOR;
            primaryDeptLabel.setDisable(!res);
            primaryDeptCombo.setDisable(!res);
        };
        role.getSelectionModel().selectedItemProperty().addListener((obs, a, b) -> refreshPrimaryDeptRow.run());
        refreshPrimaryDeptRow.run();

        LinkedHashMap<DayOfWeek, CheckBox> dayChecks = new LinkedHashMap<>();
        for (DayOfWeek dw : DayOfWeek.values()) {
            CheckBox cb = new CheckBox(dw.getDisplayName(TextStyle.SHORT, Messages.LOCALE));
            dayChecks.put(dw, cb);
        }
        if (existing != null) {
            boolean full = FteRules.isFullTime(existing.getFte());
            if (full && existing.getPreferredWeekdays().isEmpty()) {
                for (CheckBox cb : dayChecks.values()) {
                    cb.setSelected(true);
                }
            } else {
                for (var e : dayChecks.entrySet()) {
                    e.getValue().setSelected(existing.getPreferredWeekdays().contains(e.getKey().name()));
                }
            }
        } else {
            for (CheckBox cb : dayChecks.values()) {
                cb.setSelected(true);
            }
        }

        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(8);
        form.setPadding(new Insets(16));
        int r = 0;
        form.add(new Label(Messages.get("editor.label.first")), 0, r);
        form.add(first, 1, r++);
        form.add(new Label(Messages.get("editor.label.last")), 0, r);
        form.add(last, 1, r++);
        form.add(new Label(Messages.get("editor.label.role")), 0, r);
        form.add(role, 1, r++);
        form.add(new Label(Messages.get("editor.label.fte")), 0, r);
        form.add(fte, 1, r++);
        form.add(new Label(Messages.get("editor.label.prefdays")), 0, r);
        FlowPane dayRow = new FlowPane(6, 6);
        dayRow.getChildren().addAll(dayChecks.values());
        form.add(dayRow, 1, r++);
        Label fteHint = new Label(Messages.get("editor.fte.hint"));
        fteHint.setWrapText(true);
        fteHint.setMaxWidth(440);
        fteHint.setStyle("-fx-font-size: 10; -fx-text-fill: #555;");
        form.add(fteHint, 0, r, 2, 1);
        r++;
        form.add(new Label(Messages.get("editor.label.active")), 0, r);
        form.add(active, 1, r++);
        form.add(new Label(Messages.get("editor.label.night_pref")), 0, r);
        form.add(nightPref, 1, r++);
        form.add(primaryDeptLabel, 0, r);
        form.add(primaryDeptCombo, 1, r++);

        Button ok = new Button(Messages.get("editor.btn.ok"));
        ok.setDefaultButton(true);
        ok.setOnAction(ev -> {
            String fn = first.getText().trim();
            String ln = last.getText().trim();
            if (fn.isEmpty() && ln.isEmpty()) {
                new Alert(Alert.AlertType.WARNING, Messages.get("editor.warn.name")).showAndWait();
                return;
            }
            double f;
            try {
                f = Double.parseDouble(fte.getText().trim().replace(',', '.'));
            } catch (NumberFormatException ex) {
                new Alert(Alert.AlertType.WARNING, Messages.get("editor.warn.fte")).showAndWait();
                return;
            }
            Role rr = role.getSelectionModel().getSelectedItem();
            if (rr == null) {
                return;
            }
            if (rr == Role.RESIDENT_DOCTOR) {
                Department pd = primaryDeptCombo.getSelectionModel().getSelectedItem();
                if (pd == null) {
                    new Alert(Alert.AlertType.WARNING, Messages.get("editor.warn.primary")).showAndWait();
                    return;
                }
            }
            Doctor doc;
            if (existing == null) {
                doc = new Doctor(UUID.randomUUID().toString(), fn, ln, rr, f);
                doc.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(rr));
                doc.setTrustBasedWorkingTime(DoctorDefaults.trustBasedForRole(rr));
                doc.setNightShiftPreference(rr == Role.NIGHT_DOCTOR && nightPref.getValue() != null
                        ? nightPref.getValue() : NightShiftPreference.NONE);
                if (rr == Role.RESIDENT_DOCTOR) {
                    Department pd = primaryDeptCombo.getSelectionModel().getSelectedItem();
                    doc.setPrimaryDepartmentId(pd.getId());
                    doc.getDepartmentIds().clear();
                    doc.getDepartmentIds().add(pd.getId());
                } else {
                    doc.setPrimaryDepartmentId(null);
                    for (var dep : dataset.getDepartments()) {
                        doc.getDepartmentIds().add(dep.getId());
                    }
                }
            } else {
                doc = existing;
                doc.setFirstName(fn);
                doc.setLastName(ln);
                doc.setRole(rr);
                doc.setFte(f);
                doc.getEligibleShiftTypes().clear();
                doc.getEligibleShiftTypes().addAll(DoctorDefaults.eligibleShiftsForRole(rr));
                doc.setTrustBasedWorkingTime(DoctorDefaults.trustBasedForRole(rr));
                doc.setNightShiftPreference(rr == Role.NIGHT_DOCTOR && nightPref.getValue() != null
                        ? nightPref.getValue() : NightShiftPreference.NONE);
                if (rr == Role.RESIDENT_DOCTOR) {
                    Department pd = primaryDeptCombo.getSelectionModel().getSelectedItem();
                    doc.setPrimaryDepartmentId(pd.getId());
                    doc.getDepartmentIds().clear();
                    doc.getDepartmentIds().add(pd.getId());
                } else {
                    doc.setPrimaryDepartmentId(null);
                    doc.getDepartmentIds().clear();
                    for (var dep : dataset.getDepartments()) {
                        doc.getDepartmentIds().add(dep.getId());
                    }
                }
            }
            if (!applyPreferredFromChecks(doc, f, dayChecks)) {
                return;
            }
            doc.setActive(activeYes.equals(active.getSelectionModel().getSelectedItem()));
            onDone.accept(doc);
            d.close();
        });

        Button cancel = new Button(Messages.get("fx.dialog.cancel"));
        cancel.setCancelButton(true);
        cancel.setOnAction(ev -> d.close());

        HBox row = new HBox(8, ok, cancel);
        row.setPadding(new Insets(0, 16, 16, 16));
        d.setScene(new Scene(new VBox(form, row), 560, 560));
        d.showAndWait();
    }

    private static boolean applyPreferredFromChecks(Doctor doc, double f,
                                                    LinkedHashMap<DayOfWeek, CheckBox> dayChecks) {
        if (FteRules.isFullTime(f)) {
            doc.getPreferredWeekdays().clear();
            return true;
        }
        long monFriSelected = dayChecks.entrySet().stream()
                .filter(e -> e.getKey().getValue() <= 5 && e.getValue().isSelected())
                .count();
        int expected = FteRules.expectedWeekdaySelections(f);
        if (monFriSelected != expected) {
            new Alert(Alert.AlertType.WARNING, Messages.get("editor.warn.parttime_days", expected)).showAndWait();
            return false;
        }
        doc.getPreferredWeekdays().clear();
        for (var e : dayChecks.entrySet()) {
            if (e.getValue().isSelected()) {
                doc.getPreferredWeekdays().add(e.getKey().name());
            }
        }
        return true;
    }

    private static String formatPreferredDaysBrief(Doctor doc) {
        if (doc == null) {
            return "";
        }
        if (FteRules.isFullTime(doc.getFte()) && doc.getPreferredWeekdays().isEmpty()) {
            return Messages.get("preferredDays.all");
        }
        if (doc.getPreferredWeekdays().isEmpty()) {
            return "—";
        }
        return doc.getPreferredWeekdays().stream()
                .sorted()
                .map(s -> {
                    try {
                        return DayOfWeek.valueOf(s).getDisplayName(TextStyle.SHORT, Messages.LOCALE);
                    } catch (Exception e) {
                        return s;
                    }
                })
                .collect(Collectors.joining(", "));
    }

    private static Tab absencesTab(HospitalDataset dataset, DataStorageService storage, Runnable onSaved, Stage w) {
        ObservableList<Absence> items = FXCollections.observableArrayList(dataset.getAbsences());

        TableView<Absence> table = new TableView<>(items);
        TableColumn<Absence, String> colDoc = new TableColumn<>(Messages.get("editor.col.doctor"));
        colDoc.setCellValueFactory(c -> {
            String id = c.getValue().getDoctorId();
            String name = dataset.getDoctors().stream()
                    .filter(d -> d.getId().equals(id))
                    .map(Doctor::getFullName)
                    .findFirst()
                    .orElse(id);
            return new javafx.beans.property.SimpleStringProperty(name);
        });
        TableColumn<Absence, AbsenceType> colType = new TableColumn<>(Messages.get("editor.col.type"));
        colType.setCellValueFactory(new PropertyValueFactory<>("type"));
        colType.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(AbsenceType item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.description());
            }
        });
        TableColumn<Absence, LocalDate> colStart = new TableColumn<>(Messages.get("editor.col.start"));
        colStart.setCellValueFactory(new PropertyValueFactory<>("startDate"));
        TableColumn<Absence, LocalDate> colEnd = new TableColumn<>(Messages.get("editor.col.end"));
        colEnd.setCellValueFactory(new PropertyValueFactory<>("endDate"));
        colEnd.setCellFactory(column -> new TableCell<Absence, LocalDate>() {
            @Override
            protected void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    return;
                }
                LocalDate e = getTableRow().getItem().getEndDate();
                setText(e == null ? "—" : e.toString());
            }
        });
        table.getColumns().addAll(colDoc, colType, colStart, colEnd);

        Button add = new Button(Messages.get("editor.btn.add_absence"));
        add.setOnAction(e -> editAbsenceDialog(w, dataset, null, a -> {
            dataset.getAbsences().add(a);
            items.add(a);
            persist(storage, dataset, onSaved);
        }));

        Button edit = new Button(Messages.get("editor.btn.edit"));
        edit.setOnAction(e -> {
            Absence sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                return;
            }
            editAbsenceDialog(w, dataset, sel, a -> {
                int i = items.indexOf(sel);
                items.set(i, a);
                persist(storage, dataset, onSaved);
            });
        });

        Button remove = new Button(Messages.get("editor.btn.remove"));
        remove.setOnAction(e -> {
            Absence sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                return;
            }
            dataset.getAbsences().remove(sel);
            items.remove(sel);
            persist(storage, dataset, onSaved);
        });

        Button save = new Button(Messages.get("editor.btn.save"));
        save.setOnAction(e -> persist(storage, dataset, onSaved));

        HBox buttons = new HBox(8, add, edit, remove, save);
        buttons.setPadding(new Insets(8));
        VBox content = new VBox(8, table, buttons);
        VBox.setVgrow(table, javafx.scene.layout.Priority.ALWAYS);
        Tab tab = new Tab(Messages.get("editor.tab.absences"), content);
        tab.setClosable(false);
        return tab;
    }

    private static void editAbsenceDialog(Stage owner, HospitalDataset dataset, Absence existing,
                                          java.util.function.Consumer<Absence> onDone) {
        if (dataset.getDoctors().isEmpty()) {
            new Alert(Alert.AlertType.INFORMATION, Messages.get("editor.warn.need_doctor")).showAndWait();
            return;
        }
        Stage d = new Stage();
        d.initOwner(owner);
        d.initModality(Modality.WINDOW_MODAL);
        d.setTitle(existing == null ? Messages.get("editor.dialog.new_absence") : Messages.get("editor.dialog.edit_absence"));

        ComboBox<Doctor> doctors = new ComboBox<>(FXCollections.observableArrayList(dataset.getDoctors()));
        doctors.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Doctor item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getFullName());
            }
        });
        doctors.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Doctor item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getFullName());
            }
        });
        if (existing != null) {
            dataset.getDoctors().stream()
                    .filter(x -> x.getId().equals(existing.getDoctorId()))
                    .findFirst()
                    .ifPresent(doctors.getSelectionModel()::select);
        } else {
            doctors.getSelectionModel().selectFirst();
        }

        DatePicker start = new DatePicker(existing != null ? existing.getStartDate() : LocalDate.now());
        DatePicker end = new DatePicker();
        if (existing != null) {
            end.setValue(existing.getEndDate());
        } else {
            end.setValue(LocalDate.now());
        }
        ComboBox<AbsenceType> type = new ComboBox<>(FXCollections.observableArrayList(AbsenceType.values()));
        type.setConverter(new StringConverter<>() {
            @Override
            public String toString(AbsenceType object) {
                return object == null ? "" : object.description();
            }

            @Override
            public AbsenceType fromString(String string) {
                return null;
            }
        });
        type.getSelectionModel().select(existing != null ? existing.getType() : AbsenceType.VACATION);

        Runnable syncEndFieldToType = () -> {
            if (type.getSelectionModel().getSelectedItem() == AbsenceType.RESIGNATION) {
                end.setDisable(true);
                end.setValue(null);
            } else {
                end.setDisable(false);
                if (end.getValue() == null) {
                    LocalDate s = start.getValue();
                    end.setValue(s != null ? s : LocalDate.now());
                }
            }
        };
        type.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> syncEndFieldToType.run());
        syncEndFieldToType.run();

        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(8);
        form.setPadding(new Insets(16));
        int r = 0;
        form.add(new Label(Messages.get("editor.label.doctor")), 0, r);
        form.add(doctors, 1, r++);
        form.add(new Label(Messages.get("editor.label.start")), 0, r);
        form.add(start, 1, r++);
        form.add(new Label(Messages.get("editor.label.end")), 0, r);
        form.add(end, 1, r++);
        form.add(new Label(Messages.get("editor.label.type")), 0, r);
        form.add(type, 1, r++);

        Button ok = new Button(Messages.get("editor.btn.ok"));
        ok.setDefaultButton(true);
        ok.setOnAction(ev -> {
            Doctor doc = doctors.getSelectionModel().getSelectedItem();
            if (doc == null) {
                return;
            }
            LocalDate s = start.getValue();
            AbsenceType t = type.getSelectionModel().getSelectedItem();
            if (t == null) {
                return;
            }
            if (s == null) {
                new Alert(Alert.AlertType.WARNING, Messages.get("editor.warn.start")).showAndWait();
                return;
            }
            LocalDate en;
            if (t == AbsenceType.RESIGNATION) {
                en = null;
            } else {
                en = end.getValue();
                if (en == null) {
                    new Alert(Alert.AlertType.WARNING, Messages.get("editor.warn.end")).showAndWait();
                    return;
                }
                if (en.isBefore(s)) {
                    new Alert(Alert.AlertType.WARNING, Messages.get("editor.warn.end_order")).showAndWait();
                    return;
                }
            }
            Absence abs;
            if (existing == null) {
                abs = new Absence(UUID.randomUUID().toString(), doc.getId(), s, en, t);
            } else {
                abs = existing;
                abs.setDoctorId(doc.getId());
                abs.setStartDate(s);
                abs.setEndDate(en);
                abs.setType(t);
            }
            onDone.accept(abs);
            d.close();
        });
        Button cancel = new Button(Messages.get("fx.dialog.cancel"));
        cancel.setCancelButton(true);
        cancel.setOnAction(ev -> d.close());

        HBox row = new HBox(8, ok, cancel);
        row.setPadding(new Insets(0, 16, 16, 16));
        d.setScene(new Scene(new VBox(form, row)));
        d.showAndWait();
    }

    private static void persist(DataStorageService storage, HospitalDataset dataset, Runnable onSaved) {
        try {
            storage.saveDataset(dataset);
            onSaved.run();
        } catch (IOException ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }
}

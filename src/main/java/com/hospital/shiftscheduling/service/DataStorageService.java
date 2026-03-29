package com.hospital.shiftscheduling.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.shiftscheduling.model.HospitalDataset;
import com.hospital.shiftscheduling.model.PlanningSnapshot;
import com.hospital.shiftscheduling.storage.JsonMapperFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Load and save data as JSON under {@code data/}.
 */
public final class DataStorageService {

    private static final String DATA_DIR = "data";
    private static final String DATASET_FILE = "dataset.json";
    private static final String SNAPSHOT_FILE = "last_planning.json";

    private final Path root;
    private final ObjectMapper mapper;

    public DataStorageService() {
        this(Paths.get(DATA_DIR));
    }

    public DataStorageService(Path dataDirectory) {
        this.root = dataDirectory;
        this.mapper = JsonMapperFactory.create();
    }

    public Path getDataDirectory() {
        return root;
    }

    public HospitalDataset loadDataset() throws IOException {
        Path file = root.resolve(DATASET_FILE);
        if (!Files.exists(file)) {
            Files.createDirectories(root);
            HospitalDataset sample = SampleDataFactory.createDemoDataset();
            saveDataset(sample);
            return sample;
        }
        HospitalDataset dataset = mapper.readValue(file.toFile(), HospitalDataset.class);
        for (com.hospital.shiftscheduling.model.Doctor d : dataset.getDoctors()) {
            d.normalizeAfterLoad();
            DoctorDefaults.migrateWeekendEligibility(d);
            DoctorDefaults.mergeRoleDefaultEligibility(d);
            DoctorDefaults.sanitizeBackupForNightDoctor(d);
            DoctorDefaults.sanitizeNightDoctorOnlyNightShifts(d);
            DoctorDefaults.sanitizeSpaetOnlyResidents(d);
            DoctorDefaults.sanitizeNightEligibilityForRole(d);
            DoctorDefaults.sanitizeChiefLeadShiftTypes(d);
            DoctorDefaults.sanitizeSeniorDoctorShiftTypes(d);
            DoctorDefaults.sanitizeResidentShiftTypes(d);
        }
        return dataset;
    }

    public void saveDataset(HospitalDataset dataset) throws IOException {
        Files.createDirectories(root);
        mapper.writerWithDefaultPrettyPrinter().writeValue(root.resolve(DATASET_FILE).toFile(), dataset);
    }

    public void saveSnapshot(PlanningSnapshot snapshot) throws IOException {
        Files.createDirectories(root);
        mapper.writerWithDefaultPrettyPrinter().writeValue(root.resolve(SNAPSHOT_FILE).toFile(), snapshot);
    }

    public PlanningSnapshot loadSnapshot() throws IOException {
        Path file = root.resolve(SNAPSHOT_FILE);
        if (!Files.exists(file)) {
            return null;
        }
        return mapper.readValue(file.toFile(), PlanningSnapshot.class);
    }
}

# Doctor Shift Scheduling System

Desktop application for hospital doctor shift scheduling with a calendar view, master-data editor, automated planning, and basic reports. All data is stored in JSON files, so no database server is required.

## Main features

- Monthly calendar view for doctor schedules
- Editing of departments, doctors, absences, and planning settings
- Automated shift planning with constraint checks
- JSON-based persistence
- Graphical desktop interface and console mode

## Requirements

Before running the project, make sure the following software is installed.

**JDK 17 or newer**  
A standard OpenJDK distribution is sufficient, for example Eclipse Temurin, Amazon Corretto, or Microsoft Build of OpenJDK.

**Apache Maven 3.8 or newer**  
Maven is required for dependency management, project build, test execution, and application startup.

**Internet connection (first run only)**  
During the first build or launch, Maven downloads required libraries such as JavaFX, Jackson, and JUnit into the local Maven cache (`.m2/repository`).

Check the installation in a terminal:

```bash
java -version
mvn -version
```

You should see Java 17+ and Maven 3.8+ in the output.

## Run locally

1. **Get the project** — clone the repository (or download and extract the archive), then open a terminal in the project root (the folder that contains `pom.xml`).

   ```bash
   git clone https://github.com/avocenzuk/Doctor-Shift-Scheduling-System.git
   cd Doctor-Shift-Scheduling-System
   ```

2. **Graphical UI (JavaFX)** — from the project root, run:

   ```bash
   mvn javafx:run
   ```

   The first run may take a few minutes while Maven downloads dependencies.

3. **Console mode** — text menu without a GUI:

   ```bash
   mvn exec:java -Pconsole
   ```

   This passes `--console` to the application (see `pom.xml` profile `console`).

### Data files

The app reads and writes JSON under a `data/` directory **relative to the current working directory**. Always start the commands above from the project root so `data/dataset.json` and `data/last_planning.json` are created next to `pom.xml`. If `dataset.json` is missing, a demo dataset is generated automatically.

### Build and tests (optional)

```bash
mvn clean package    # compile, run unit tests, build JAR under target/
mvn test             # tests only
```

For day-to-day use, `mvn javafx:run` is enough; the JAR is a plain manifest JAR — running the desktop UI is still easiest via the JavaFX Maven goal above.
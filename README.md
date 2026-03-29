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
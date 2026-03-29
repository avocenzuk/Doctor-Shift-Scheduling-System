package com.hospital.shiftscheduling;

import com.hospital.shiftscheduling.ui.ConsoleApplication;
import javafx.application.Application;

/**
 * Entry point: JavaFX UI by default; use {@code --console} for text menu.
 */
public final class ShiftSchedulingApplication {

    private ShiftSchedulingApplication() {
    }

    public static void main(String[] args) {
        if (args.length > 0 && "--console".equals(args[0])) {
            try {
                new ConsoleApplication().run();
            } catch (Exception e) {
                System.err.println(e.getMessage());
                e.printStackTrace();
            }
            return;
        }
        Application.launch(com.hospital.shiftscheduling.ui.fx.FxApplication.class, args);
    }
}

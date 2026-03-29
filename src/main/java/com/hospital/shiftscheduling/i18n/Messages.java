package com.hospital.shiftscheduling.i18n;

import com.hospital.shiftscheduling.model.NightShiftPreference;
import com.hospital.shiftscheduling.model.Role;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;

/**
 * German UI and report strings for the clinic-facing application (resources: messages.properties, UTF-8).
 * Code identifiers stay English; user-visible text is loaded from the bundle.
 */
public final class Messages {

    /** Locale for dates and weekday names in the UI. */
    public static final Locale LOCALE = Locale.GERMAN;

    private static final ResourceBundle BUNDLE = load();

    private Messages() {
    }

    private static ResourceBundle load() {
        String path = "com/hospital/shiftscheduling/i18n/messages.properties";
        try (var in = Messages.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource: " + path);
            }
            return new PropertyResourceBundle(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static String get(String key) {
        try {
            return BUNDLE.getString(key);
        } catch (MissingResourceException e) {
            return "!" + key + "!";
        }
    }

    public static String get(String key, Object... args) {
        return MessageFormat.format(get(key), args);
    }

    public static String role(Role r) {
        return get("role." + r.name());
    }

    public static String roleHeader(Role r) {
        return get("role.header." + r.name());
    }

    public static String nightPreference(NightShiftPreference p) {
        if (p == null) {
            return "";
        }
        return get("nightPref." + p.name());
    }
}

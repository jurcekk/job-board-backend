package com.jobboard.common;

import java.util.Locale;

/** Small helpers for cleaning up text from requests before it's stored. */
public final class Text {

    private Text() {
    }

    /** "  Ljubljana " → "Ljubljana"; "" and "   " → null, so "nothing" is always stored as NULL. */
    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** "si" → "SI"; null stays null. */
    public static String countryCode(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }
}

package com.jobboard.common;

/**
 * Builds safe LIKE patterns. In LIKE, % and _ are wildcards, so a search for "100%" would match
 * everything; escaping them makes them plain characters. Use with
 * {@code cb.like(path, Like.contains(text), Like.ESCAPE)}.
 */
public final class Like {

    /** "!" rather than a backslash: a backslash also means something in MySQL string literals. */
    public static final char ESCAPE = '!';

    private Like() {
    }

    /** "java" → "%java%"; "100%" → "%100!%%". */
    public static String contains(String text) {
        return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}

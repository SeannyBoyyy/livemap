package dev.livemap.agent;

import java.util.regex.Pattern;

/** Replaces the values in a query with ?, so equal queries look equal and no data is shown. */
final class Sql {

    private static final Pattern STRINGS = Pattern.compile("'[^']*(?:''[^']*)*'");
    private static final Pattern NUMBERS = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b");
    private static final Pattern LISTS = Pattern.compile("\\(\\s*\\?(?:\\s*,\\s*\\?)+\\s*\\)");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private Sql() {
    }

    static String normalize(String sql) {
        String result = STRINGS.matcher(sql).replaceAll("?");
        result = NUMBERS.matcher(result).replaceAll("?");
        result = LISTS.matcher(result).replaceAll("(?)");
        return SPACES.matcher(result).replaceAll(" ").trim();
    }
}

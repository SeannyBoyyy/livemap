package dev.livemap.agent;

import java.util.regex.Pattern;

/** Replaces the values in a query with ?, so equal queries look equal and no data is shown. */
final class Sql {

    // "*+" and "++" mean "never go back". With a plain "*" or "+" around a group, Java kept track of every
    // round and crashed (StackOverflowError) on long texts and long lists such as IN (?, ?, ...).
    // STRINGS is one 'quoted' piece, or several side by side, because '' inside a text makes two pieces.
    private static final Pattern STRINGS = Pattern.compile("(?:'[^']*+')++");
    private static final Pattern NUMBERS = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b");
    private static final Pattern LISTS = Pattern.compile("\\(\\s*+\\?(?:\\s*+,\\s*+\\?)++\\s*+\\)");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private Sql() {
    }

    static String normalize(String sql) {
        String result = hideText(sql);
        result = NUMBERS.matcher(result).replaceAll("?");
        result = LISTS.matcher(result).replaceAll("(?)");
        return SPACES.matcher(result).replaceAll(" ").trim();
    }

    private static String hideText(String sql) {
        // MySQL reads \' as a quote inside the text. Other databases read it as a backslash and then the
        // end of the text. We can't tell which is meant, so hide all from the first quote to the last.
        if (sql.contains("\\'")) {
            return sql.substring(0, sql.indexOf('\'')) + "?" + sql.substring(sql.lastIndexOf('\'') + 1);
        }
        return STRINGS.matcher(sql).replaceAll("?");
    }
}

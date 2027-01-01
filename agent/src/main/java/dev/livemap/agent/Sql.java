package dev.livemap.agent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Replaces the values in a query with ? and leaves out comments, so equal queries look equal and no data is shown. */
final class Sql {

    // "*+" and "++" mean "never go back". With a plain "*" or "+" around a group, Java kept track of every
    // round and crashed (StackOverflowError) on long texts and long lists such as IN (?, ?, ...).
    // PARTS finds the places where a quote can matter. It reads from left to right, so a quote inside a
    // comment starts no text, and a -- inside a text starts no comment.
    private static final Pattern PARTS = Pattern.compile(
            // text: 'text' (which can be several quoted pieces side by side, because '' inside a text makes
            // two), or PostgreSQL's $$text$$ and $tag$text$tag$
            "(?<text>(?:'[^']*+')++|(?<![\\w$])\\$(?<tag>(?:[A-Za-z_]\\w*+)?)\\$.*?\\$\\k<tag>\\$)"
            // comment: -- or # (MySQL) up to the end of the line, or /* */
            + "|(?<comment>--[^\\r\\n]*+|#(?=\\s)[^\\r\\n]*+|/\\*.*?(?:\\*/|\\z))"
            // name: a "name" or `name`
            + "|(?<name>\"[^\"]*+\"|`[^`]*+`)"
            // stray: a ' or $$ that is never closed
            + "|(?<stray>'|(?<![\\w$])\\$(?:[A-Za-z_]\\w*+)?\\$)",
            Pattern.DOTALL);
    // NUMBERS is 42 or 3.14, and also 0x1F, 0b101 or 1e5.
    private static final Pattern NUMBERS =
            Pattern.compile("\\b(?:0[xXbB]\\p{XDigit}+|\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)\\b");
    private static final Pattern LISTS = Pattern.compile("\\(\\s*+\\?(?:\\s*+,\\s*+\\?)++\\s*+\\)");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private Sql() {
    }

    static String normalize(String sql) {
        return normalize(sql, false);
    }

    static String normalize(String sql, boolean failed) {
        String result = hideTextAndComments(sql, failed);
        result = NUMBERS.matcher(result).replaceAll("?");
        result = LISTS.matcher(result).replaceAll("(?)");
        return SPACES.matcher(result).replaceAll(" ").trim();
    }

    private static String hideTextAndComments(String sql, boolean failed) {
        // Some queries can't be read safely: a failed one may be broken, MySQL reads \' and \" unlike other
        // databases, and a stray quote shows that something is off. Those are shown only up to their first
        // value, and anything in quotes counts as a value unless it is a single word, such as "user".
        boolean unsure = failed || sql.contains("\\'") || sql.contains("\\\"") || hasStray(sql);
        StringBuilder out = new StringBuilder();
        Matcher part = PARTS.matcher(sql);
        while (part.find()) {
            String name = part.group("name");
            if (part.group("comment") != null) {
                part.appendReplacement(out, " ");
            } else if (name != null && (!unsure || name.matches(".\\w*+."))) {
                part.appendReplacement(out, Matcher.quoteReplacement(name));
            } else {
                part.appendReplacement(out, "?");
                if (unsure) {
                    return out.toString();
                }
            }
        }
        return part.appendTail(out).toString();
    }

    private static boolean hasStray(String sql) {
        Matcher part = PARTS.matcher(sql);
        while (part.find()) {
            if (part.group("stray") != null) {
                return true;
            }
        }
        return false;
    }
}

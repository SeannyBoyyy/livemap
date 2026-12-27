package dev.livemap.agent;

import java.util.regex.Pattern;

/** Turns "/users/42" into "/users/{id}", so equal calls look equal and no ids or tokens are shown. */
final class UrlPath {

    // a number, a UUID, or any long part with a digit in it (hashes and access tokens)
    private static final Pattern ID = Pattern.compile(
            "\\d+|\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}|(?=[^/]*\\d)[^/]{20,}");

    private UrlPath() {
    }

    static String template(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        String[] parts = path.split("/", -1);
        for (int i = 0; i < parts.length; i++) {
            if (ID.matcher(parts[i]).matches()) {
                parts[i] = "{id}";
            }
        }
        return String.join("/", parts);
    }
}

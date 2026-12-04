package com.devforge.common.text;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Normalises user-provided (and later AI-provided) text before it is persisted. Output is still
 * treated as untrusted and is always escaped when rendered.
 */
public final class TextSanitizer {

    /** Control characters except tab, line feed and carriage return. */
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\t\\n\\r]]");
    private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+");

    private TextSanitizer() {
    }

    /** Single-line text: control characters removed, whitespace collapsed, trimmed, truncated. */
    public static String singleLine(String input, int maxLength) {
        if (input == null) {
            return null;
        }
        String cleaned = CONTROL.matcher(Normalizer.normalize(input, Normalizer.Form.NFC)).replaceAll("");
        cleaned = WHITESPACE_RUN.matcher(cleaned).replaceAll(" ").strip();
        return truncate(cleaned, maxLength);
    }

    /** Multi-line text: control characters removed (newlines kept), line endings unified, trimmed. */
    public static String multiLine(String input, int maxLength) {
        if (input == null) {
            return null;
        }
        String cleaned = Normalizer.normalize(input, Normalizer.Form.NFC).replace("\r\n", "\n").replace('\r', '\n');
        cleaned = CONTROL.matcher(cleaned).replaceAll("").strip();
        return truncate(cleaned, maxLength);
    }

    private static String truncate(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        int end = maxLength;
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }
}

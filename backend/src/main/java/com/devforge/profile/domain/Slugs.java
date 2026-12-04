package com.devforge.profile.domain;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Canonical identifiers for technology names, so "Node.js", "nodejs" and "NodeJS" resolve to the
 * same catalog entry. Symbols that carry meaning in technology names are spelled out first
 * (C# → csharp, C++ → cpp).
 */
public final class Slugs {

    public static final int MAX_LENGTH = 48;

    private Slugs() {
    }

    public static String of(String name) {
        if (name == null) {
            return "";
        }
        String slug = Normalizer.normalize(name, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace("++", "pp")
                .replace("+", "plus")
                .replace("#", "sharp")
                .replace(".", "")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        return slug.length() > MAX_LENGTH ? slug.substring(0, MAX_LENGTH).replaceAll("-+$", "") : slug;
    }
}

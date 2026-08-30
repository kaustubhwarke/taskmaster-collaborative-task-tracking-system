package com.taskmaster.common.util;

import java.util.Locale;
import java.util.regex.Pattern;

public final class SlugUtils {

    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    private SlugUtils() {
    }

    public static String slugify(String input) {
        String normalized = input.toLowerCase(Locale.ROOT).trim();
        String slug = NON_ALNUM.matcher(normalized).replaceAll("-");
        slug = slug.replaceAll("^-+", "").replaceAll("-+$", "");
        return slug.isBlank() ? "team" : slug;
    }
}

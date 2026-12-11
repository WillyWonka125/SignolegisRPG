package io.github.willywonka125.SignolegisRPG.worldgen.config;

import java.util.Locale;

/** Architectural style of a settlement: drives building types, street surfaces and density. */
public enum Style {
    VILLAGE, TOWN, CITY;

    public static Style parse(String s, Style def) {
        if (s == null) return def;
        try {
            return valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }
}

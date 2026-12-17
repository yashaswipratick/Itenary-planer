package com.roamplan.history;

import com.roamplan.catalog.Destination;
import com.roamplan.catalog.Photo;
import com.roamplan.catalog.Place;
import com.roamplan.photos.CommonsLinks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What an edit changed. Entities are turned into snapshots (field name -> readable text) and compared field by
 * field; who and when (updatedAt, updatedBy) are part of the change itself, not of its fields.
 */
public final class Changes {

    /** Longest value kept per field; longer text is cut with "…". */
    static final int MAX_VALUE = 1000;

    private Changes() {
    }

    /** One changed field. {@code before} is null for a new entry, {@code after} null for a cleared field. */
    public record FieldChange(String field, String before, String after) {
    }

    public static Map<String, String> snapshot(Destination d) {
        Map<String, String> s = new LinkedHashMap<>();
        if (d == null) {
            return s;
        }
        put(s, "name", d.name());
        put(s, "country", d.country());
        put(s, "state", d.state());
        put(s, "district", d.district());
        put(s, "tagline", d.tagline());
        put(s, "summary", d.summary());
        put(s, "bestTime", d.bestTime());
        put(s, "historySourceUrl", d.historySourceUrl());
        put(s, "heroPhoto", d.heroPhoto() == null ? null : photo(d.heroPhoto()));
        return s;
    }

    public static Map<String, String> snapshot(Place p) {
        Map<String, String> s = new LinkedHashMap<>();
        if (p == null) {
            return s;
        }
        put(s, "name", p.name());
        put(s, "destination", p.destinationId());
        put(s, "area", p.area());
        put(s, "circuit", p.circuit());
        put(s, "tags", join(p.tags()));
        put(s, "crowd", p.crowd());
        put(s, "duration", p.duration());
        put(s, "overview", p.overview());
        put(s, "whyFamous", p.whyFamous());
        put(s, "bestTime", p.bestTime());
        put(s, "history", p.history());
        put(s, "historySourceUrl", p.historySourceUrl());
        put(s, "notes", p.notes());
        put(s, "mapQuery", p.mapQuery());
        put(s, "officialUrl", p.officialUrl());
        put(s, "nearby", join(p.nearby()));
        put(s, "photos", p.photos() == null || p.photos().isEmpty() ? null
                : String.join("\n", p.photos().stream().map(Changes::photo).toList()));
        put(s, "visibility", p.publiclyVisible() ? "Visible" : "Hidden");
        return s;
    }

    /** The fields whose text differs, in snapshot order (fields only in {@code after} come last). */
    public static List<FieldChange> diff(Map<String, String> before, Map<String, String> after) {
        Map<String, Boolean> fields = new LinkedHashMap<>();
        before.keySet().forEach(f -> fields.put(f, true));
        after.keySet().forEach(f -> fields.put(f, true));
        List<FieldChange> out = new ArrayList<>();
        for (String f : fields.keySet()) {
            String b = before.get(f);
            String a = after.get(f);
            if (!Objects.equals(b, a)) {
                out.add(new FieldChange(f, b, a));
            }
        }
        return out;
    }

    /** "Caption — Author · CC BY-SA 4.0 (File:Name.jpg)": enough to tell photos apart and see the order. */
    static String photo(Photo p) {
        String file;
        try {
            file = CommonsLinks.fileTitle(p.sourceUrl());
        } catch (IllegalArgumentException e) {
            file = p.sourceUrl();
        }
        return (p.caption() == null ? "" : p.caption() + " — ") + p.credit() + " · " + p.license() + " (" + file + ")";
    }

    private static String join(List<String> values) {
        return values == null || values.isEmpty() ? null : String.join(", ", values);
    }

    private static void put(Map<String, String> s, String field, String value) {
        if (value == null || value.isBlank()) {
            return; // absent and empty compare equal
        }
        s.put(field, value.length() <= MAX_VALUE ? value : value.substring(0, MAX_VALUE - 1) + "…");
    }
}

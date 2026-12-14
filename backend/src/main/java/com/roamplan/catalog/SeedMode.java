package com.roamplan.catalog;

import java.util.Locale;

/** How the catalogue seed (seed/catalog.json) is applied at start-up. See README "Configuration". */
enum SeedMode {
    /** Default. Apply when the seed file changed; update rows the seed wrote, never rows edited since. */
    SYNC,
    /** Apply only to an empty database (no destinations). */
    IF_EMPTY,
    /** Overwrite every seeded row, edits included. For local development only. */
    FORCE,
    /** Never touch the catalogue. */
    OFF;

    /** Marker stored in updated_by for rows written by the seed. */
    static final String SEED_AUTHOR = "seed";

    static SeedMode parse(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (v) {
            case "", "sync", "upsert" -> SYNC; // "upsert" was the old always-overwrite default: now safe
            case "if-empty" -> IF_EMPTY;
            case "force" -> FORCE;
            case "off" -> OFF;
            default -> throw new IllegalArgumentException(
                    "roamplan.seed.mode must be sync, if-empty, force or off (was '" + value + "')");
        };
    }

    /**
     * Whether the seed may write a row that currently has the given author.
     * Rows with no author predate edit tracking and were written by the seed.
     */
    boolean mayOverwrite(boolean exists, String updatedBy) {
        if (this == FORCE || !exists) {
            return true;
        }
        return updatedBy == null || SEED_AUTHOR.equals(updatedBy);
    }
}

package com.roamplan.history;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Edit history settings (prefix {@code roamplan.history}); defaults in application.yml, production values in
 * render.yaml.
 *
 * @param retentionDays how long changes are kept; Cassandra deletes older ones (0 = keep forever)
 *                      ({@code ROAMPLAN_HISTORY_RETENTION_DAYS})
 */
@ConfigurationProperties("roamplan.history")
public record HistoryProperties(int retentionDays) {

    /** Months scanned for "recent changes" when nothing expires. */
    static final int MONTHS_WHEN_KEPT_FOREVER = 36;

    public HistoryProperties {
        if (retentionDays < 0 || retentionDays > 3650) {
            throw new IllegalArgumentException("roamplan.history.retention-days must be between 0 (keep forever) and "
                    + "3650, was " + retentionDays);
        }
    }

    /** Cassandra TTL in seconds for a new change; 0 means no expiry. */
    int ttlSeconds() {
        return retentionDays * 24 * 60 * 60;
    }

    /** How many monthly partitions can hold changes that have not expired yet. */
    int monthsToScan() {
        return retentionDays == 0 ? MONTHS_WHEN_KEPT_FOREVER : retentionDays / 28 + 2;
    }
}

package com.roamplan.catalog;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.Table;

@Table("destinations")
public record Destination(
        @Id String id,
        String name,
        String country,
        String state,
        String district,
        String tagline,
        String summary,
        @Column("best_time") String bestTime,
        @Column("history_source_url") String historySourceUrl,
        @Column("hero_photo") Photo heroPhoto,
        @Column("updated_at") Instant updatedAt,
        /** "seed" for catalogue imports, otherwise the editor's identity - never sent to clients. */
        @JsonIgnore @Column("updated_by") String updatedBy) {

    Destination stamped(Instant at, String by) {
        return new Destination(id, name, country, state, district, tagline, summary, bestTime, historySourceUrl, heroPhoto, at, by);
    }
}

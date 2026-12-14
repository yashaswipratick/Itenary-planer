package com.roamplan.catalog;

import org.springframework.data.annotation.Id;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.Table;

@Table("destinations")
public record Destination(
        @Id String id,
        String name,
        String country,
        String state,
        String tagline,
        String summary,
        @Column("best_time") String bestTime,
        @Column("history_source_url") String historySourceUrl,
        @Column("hero_photo") Photo heroPhoto) {
}

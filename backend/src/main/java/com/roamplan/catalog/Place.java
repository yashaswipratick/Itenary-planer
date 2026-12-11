package com.roamplan.catalog;

import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.Table;

/** Full details of one place. */
@Table("places")
public record Place(
        @Id String id,
        @Column("destination_id") String destinationId,
        String name,
        String area,
        String circuit,
        List<String> tags,
        String crowd,
        String duration,
        String overview,
        @Column("why_famous") String whyFamous,
        @Column("best_time") String bestTime,
        String history,
        @Column("history_source_url") String historySourceUrl,
        String notes,
        @Column("map_query") String mapQuery,
        @Column("official_url") String officialUrl,
        List<String> nearby,
        List<Photo> photos) {

    public Place {
        tags = tags == null ? List.of() : tags;
        nearby = nearby == null ? List.of() : nearby;
        photos = photos == null ? List.of() : photos;
    }
}

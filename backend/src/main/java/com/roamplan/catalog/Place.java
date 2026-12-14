package com.roamplan.catalog;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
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
        List<Photo> photos,
        /** True = kept but not shown publicly. Null (seeded rows) = visible. */
        Boolean hidden,
        @Column("updated_at") Instant updatedAt,
        /** "seed" for catalogue imports, otherwise the editor's identity - never sent to clients. */
        @JsonIgnore @Column("updated_by") String updatedBy) {

    public Place {
        tags = tags == null ? List.of() : tags;
        nearby = nearby == null ? List.of() : nearby;
        photos = photos == null ? List.of() : photos;
    }

    Place stamped(Instant at, String by) {
        return new Place(id, destinationId, name, area, circuit, tags, crowd, duration, overview, whyFamous, bestTime,
                history, historySourceUrl, notes, mapQuery, officialUrl, nearby, photos, hidden, at, by);
    }

    /** Whether the public site may show this place. (Not named isX/getX, so it is not serialised.) */
    public boolean publiclyVisible() {
        return !Boolean.TRUE.equals(hidden);
    }
}

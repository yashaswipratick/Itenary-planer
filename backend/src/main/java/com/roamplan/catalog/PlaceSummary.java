package com.roamplan.catalog;

import java.util.List;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;
import org.springframework.data.cassandra.core.mapping.Table;

/** Card-sized view of a place, denormalised into one partition per destination. */
@Table("places_by_destination")
public record PlaceSummary(
        @PrimaryKeyColumn(name = "destination_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED) String destinationId,
        @PrimaryKeyColumn(name = "circuit", ordinal = 1, type = PrimaryKeyType.CLUSTERED) String circuit,
        @PrimaryKeyColumn(name = "name", ordinal = 2, type = PrimaryKeyType.CLUSTERED) String name,
        @PrimaryKeyColumn(name = "id", ordinal = 3, type = PrimaryKeyType.CLUSTERED) String id,
        String area,
        List<String> tags,
        String crowd,
        String duration,
        String overview,
        @Column("best_time") String bestTime,
        @Column("photo_count") Integer photoCount,
        @Column("cover_photo") Photo coverPhoto,
        Boolean hidden) {

    public PlaceSummary {
        tags = tags == null ? List.of() : tags;
    }

    static PlaceSummary of(Place p) {
        return new PlaceSummary(p.destinationId(), p.circuit(), p.name(), p.id(), p.area(), p.tags(),
                p.crowd(), p.duration(), p.overview(), p.bestTime(), p.photos().size(),
                p.photos().isEmpty() ? null : p.photos().getFirst(), p.hidden());
    }
}

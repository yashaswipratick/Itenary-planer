package com.roamplan.catalog;

import java.util.List;
import org.springframework.data.cassandra.core.mapping.MapId;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface PlaceSummaryRepository extends CassandraRepository<PlaceSummary, MapId> {
    List<PlaceSummary> findByDestinationId(String destinationId);
}

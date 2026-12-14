package com.roamplan.itinerary;

import java.util.List;
import org.springframework.data.cassandra.core.mapping.MapId;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface ItinerarySummaryRepository extends CassandraRepository<ItinerarySummary, MapId> {
    List<ItinerarySummary> findByOwnerId(String ownerId);
}

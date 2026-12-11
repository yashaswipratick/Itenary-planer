package com.roamplan.itinerary;

import java.util.UUID;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface ItineraryRepository extends CassandraRepository<Itinerary, UUID> {
}

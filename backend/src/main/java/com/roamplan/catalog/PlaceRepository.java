package com.roamplan.catalog;

import org.springframework.data.cassandra.repository.CassandraRepository;

public interface PlaceRepository extends CassandraRepository<Place, String> {
}

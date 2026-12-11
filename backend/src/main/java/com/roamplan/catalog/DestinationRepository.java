package com.roamplan.catalog;

import org.springframework.data.cassandra.repository.CassandraRepository;

public interface DestinationRepository extends CassandraRepository<Destination, String> {
}

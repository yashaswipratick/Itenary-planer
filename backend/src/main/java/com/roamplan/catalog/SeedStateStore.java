package com.roamplan.catalog;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.Row;
import com.datastax.oss.driver.api.core.cql.SimpleStatement;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Remembers which version of a seed file was last applied (table seed_state). */
@Component
class SeedStateStore {

    private final CqlSession session;

    SeedStateStore(CqlSession session) {
        this.session = session;
    }

    Optional<String> appliedVersion(String name) {
        Row row = session.execute(SimpleStatement.newInstance(
                "SELECT version FROM seed_state WHERE name = ?", name)).one();
        return Optional.ofNullable(row).map(r -> r.getString("version"));
    }

    void markApplied(String name, String version, Instant at) {
        session.execute(SimpleStatement.newInstance(
                "INSERT INTO seed_state (name, version, applied_at) VALUES (?, ?, ?)", name, version, at));
    }
}

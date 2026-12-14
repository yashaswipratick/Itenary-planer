package com.roamplan.config;

import com.datastax.oss.driver.api.core.CqlSession;

/** Lets tests in other packages call package-private schema helpers. */
public final class SchemaTestAccess {

    private SchemaTestAccess() {
    }

    public static boolean addColumnIfMissing(CqlSession session, String keyspace, String table, String column,
                                             String type) {
        return CassandraSchemaConfig.addColumnIfMissing(session, keyspace, table, column, type);
    }
}

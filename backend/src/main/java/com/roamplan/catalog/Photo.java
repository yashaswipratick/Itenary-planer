package com.roamplan.catalog;

import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.UserDefinedType;

/** A freely licensed photo with attribution. Maps to the {@code photo} UDT. */
@UserDefinedType("photo")
public record Photo(
        String url,
        String caption,
        String credit,
        String license,
        @Column("source_url") String sourceUrl) {
}

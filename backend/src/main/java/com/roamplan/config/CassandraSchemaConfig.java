package com.roamplan.config;

import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.CqlSessionBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/**
 * Creates the keyspace (if missing) and applies schema.cql before the application's
 * keyspace-bound {@link CqlSession} is handed to Spring Data.
 */
@Configuration
public class CassandraSchemaConfig {

    private static final Logger log = LoggerFactory.getLogger(CassandraSchemaConfig.class);
    private static final Pattern KEYSPACE_NAME = Pattern.compile("[a-zA-Z][a-zA-Z0-9_]{0,47}");

    @Bean
    public CqlSession cassandraSession(
            ObjectProvider<CqlSessionBuilder> builders,
            @Value("${spring.cassandra.keyspace-name}") String keyspace,
            @Value("${roamplan.cassandra.keyspace-replication}") String replication) throws IOException {

        if (!KEYSPACE_NAME.matcher(keyspace).matches()) {
            throw new IllegalArgumentException("Invalid keyspace name: " + keyspace);
        }
        List<String> statements = loadSchema();

        try (CqlSession bootstrap = builders.getObject().withKeyspace((CqlIdentifier) null).build()) {
            bootstrap.execute("CREATE KEYSPACE IF NOT EXISTS " + keyspace + " WITH replication = " + replication);
            for (String cql : statements) {
                bootstrap.execute(cql.replaceFirst(
                        "(?i)^(CREATE (TYPE|TABLE) IF NOT EXISTS )", "$1" + keyspace + "."));
            }
            log.info("Cassandra schema ready in keyspace '{}' ({} statements)", keyspace, statements.size());
        }
        return builders.getObject().withKeyspace(keyspace).build();
    }

    private static List<String> loadSchema() throws IOException {
        try (InputStream in = new ClassPathResource("schema.cql").getInputStream()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replaceAll("(?m)^\\s*--.*$", "");
            return Arrays.stream(text.split(";\\s*(\\n|$)"))
                    .map(String::strip)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
    }
}

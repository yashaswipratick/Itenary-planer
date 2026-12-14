package com.roamplan.config;

import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.CqlSessionBuilder;
import com.datastax.oss.driver.api.core.config.DefaultDriverOption;
import com.datastax.oss.driver.api.core.config.DriverConfigLoader;
import com.datastax.oss.driver.api.core.cql.SimpleStatement;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Matcher;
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
    private static final Pattern ADD_COLUMN =
            Pattern.compile("(?is)^ALTER TABLE ([a-z][a-z0-9_]*) ADD ([a-z][a-z0-9_]*) ([a-z<>, ]+)$");

    @Bean
    public CqlSession cassandraSession(
            ObjectProvider<CqlSessionBuilder> builders,
            @Value("${spring.cassandra.keyspace-name}") String keyspace,
            @Value("${roamplan.cassandra.keyspace-replication}") String replication,
            @Value("${roamplan.astra.secure-bundle:}") String astraBundle,
            @Value("${roamplan.astra.token:}") String astraToken,
            @Value("${roamplan.astra.token-file:}") String astraTokenFile) throws IOException {

        if (!KEYSPACE_NAME.matcher(keyspace).matches()) {
            throw new IllegalArgumentException("Invalid keyspace name: " + keyspace);
        }
        boolean astra = !astraBundle.isBlank();
        String token = astra ? AstraToken.resolve(astraToken, astraTokenFile) : null;
        Path bundlePath = astra ? AstraBundle.resolve(astraBundle) : null;
        Supplier<CqlSessionBuilder> builder = astra ? () -> astraBuilder(bundlePath, token) : builders::getObject;
        List<String> statements = loadSchema();

        try (CqlSession bootstrap = builder.get().withKeyspace((CqlIdentifier) null).build()) {
            if (astra) {
                // Astra does not allow CREATE KEYSPACE over CQL: create it in the Astra console.
                log.info("Connected to Astra DB; expecting keyspace '{}' to exist", keyspace);
            } else {
                bootstrap.execute("CREATE KEYSPACE IF NOT EXISTS " + keyspace + " WITH replication = " + replication);
            }
            int added = 0;
            for (String cql : statements) {
                Matcher alter = ADD_COLUMN.matcher(cql);
                if (alter.matches()) {
                    added += addColumnIfMissing(bootstrap, keyspace, alter.group(1), alter.group(2), alter.group(3)) ? 1 : 0;
                } else {
                    bootstrap.execute(cql.replaceFirst(
                            "(?i)^(CREATE (TYPE|TABLE) IF NOT EXISTS )", "$1" + keyspace + "."));
                }
            }
            log.info("Cassandra schema ready in keyspace '{}' ({} statements, {} columns added)",
                    keyspace, statements.size(), added);
        }
        return builder.get().withKeyspace(keyspace).build();
    }

    /** DataStax Astra DB: secure connect bundle + application token (client id is the literal "token"). */
    private static CqlSessionBuilder astraBuilder(Path path, String token) {
        DriverConfigLoader config = DriverConfigLoader.programmaticBuilder()
                .withDuration(DefaultDriverOption.REQUEST_TIMEOUT, Duration.ofSeconds(15))
                .withDuration(DefaultDriverOption.CONNECTION_INIT_QUERY_TIMEOUT, Duration.ofSeconds(15))
                .withDuration(DefaultDriverOption.CONTROL_CONNECTION_TIMEOUT, Duration.ofSeconds(15))
                .withDuration(DefaultDriverOption.METADATA_SCHEMA_REQUEST_TIMEOUT, Duration.ofSeconds(30))
                .build();
        return CqlSession.builder()
                .withCloudSecureConnectBundle(path)
                .withAuthCredentials("token", token)
                .withConfigLoader(config);
    }

    /**
     * Cassandra has no portable "ADD COLUMN IF NOT EXISTS" (Astra included), so check system_schema first.
     * Returns true when the column was added.
     */
    private static boolean addColumnIfMissing(CqlSession session, String keyspace, String table, String column, String type) {
        boolean exists = session.execute(SimpleStatement.newInstance(
                "SELECT column_name FROM system_schema.columns WHERE keyspace_name = ? AND table_name = ? AND column_name = ?",
                keyspace, table, column)).one() != null;
        if (exists) {
            return false;
        }
        session.execute("ALTER TABLE " + keyspace + "." + table + " ADD " + column + " " + type);
        log.info("Added column {}.{} ({})", table, column, type);
        return true;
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

package com.roamplan.config;

import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.CqlSessionBuilder;
import com.datastax.oss.driver.api.core.config.DefaultDriverOption;
import com.datastax.oss.driver.api.core.config.DriverConfigLoader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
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
            @Value("${roamplan.cassandra.keyspace-replication}") String replication,
            @Value("${roamplan.astra.secure-bundle:}") String astraBundle,
            @Value("${roamplan.astra.token:}") String astraToken,
            @Value("${roamplan.astra.token-file:}") String astraTokenFile) throws IOException {

        if (!KEYSPACE_NAME.matcher(keyspace).matches()) {
            throw new IllegalArgumentException("Invalid keyspace name: " + keyspace);
        }
        boolean astra = !astraBundle.isBlank();
        String token = astra ? AstraToken.resolve(astraToken, astraTokenFile) : null;
        Supplier<CqlSessionBuilder> builder = astra ? () -> astraBuilder(astraBundle, token) : builders::getObject;
        List<String> statements = loadSchema();

        try (CqlSession bootstrap = builder.get().withKeyspace((CqlIdentifier) null).build()) {
            if (astra) {
                // Astra does not allow CREATE KEYSPACE over CQL: create it in the Astra console.
                log.info("Connected to Astra DB; expecting keyspace '{}' to exist", keyspace);
            } else {
                bootstrap.execute("CREATE KEYSPACE IF NOT EXISTS " + keyspace + " WITH replication = " + replication);
            }
            for (String cql : statements) {
                bootstrap.execute(cql.replaceFirst(
                        "(?i)^(CREATE (TYPE|TABLE) IF NOT EXISTS )", "$1" + keyspace + "."));
            }
            log.info("Cassandra schema ready in keyspace '{}' ({} statements)", keyspace, statements.size());
        }
        return builder.get().withKeyspace(keyspace).build();
    }

    /** DataStax Astra DB: secure connect bundle + application token (client id is the literal "token"). */
    private static CqlSessionBuilder astraBuilder(String bundle, String token) {
        Path path = Path.of(bundle);
        if (!Files.isReadable(path)) {
            throw new IllegalStateException("Astra secure connect bundle not readable: " + path);
        }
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

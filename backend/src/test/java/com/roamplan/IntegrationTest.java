package com.roamplan;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.cassandra.CassandraContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base for integration tests (*IT): the whole application on a random port, against a real Cassandra in Docker.
 * One container and one Spring context are shared by every IT class (same configuration), so the schema is
 * created and the catalogue seeded once per run. Tests that change shared data must restore it.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"roamplan.seed.mode=sync", "roamplan.site-url=" + TestConstants.SITE_URL,
                "roamplan.cors.allowed-origins=" + TestConstants.SITE_ORIGIN,
                "roamplan.auth.google-client-id=" + TestConstants.CLIENT_ID,
                "roamplan.auth.admin-emails=" + TestConstants.ADMIN_EMAILS_SETTING,
                "roamplan.auth.google-jwk-set-uri=" + TestConstants.JWK_SET_URI,
                "roamplan.auth.google-issuers=" + TestConstants.ISSUER + "," + TestConstants.SHORT_ISSUER})
@Import(TestGoogleTokens.Config.class)
public abstract class IntegrationTest {

    @ServiceConnection
    static final CassandraContainer CASSANDRA = new CassandraContainer("cassandra:5.0")
            // Keep the test node small: CI runners have ~7 GB and the default heap is sized for a server.
            .withEnv("MAX_HEAP_SIZE", "512M")
            .withEnv("HEAP_NEWSIZE", "128M");

    /** A stand-in for the Wikimedia Commons API, so tests never call the real one. */
    @DynamicPropertySource
    static void commons(DynamicPropertyRegistry registry) {
        registry.add("roamplan.commons.api-url", StubCommons::apiUrl);
        registry.add("roamplan.commons.user-agent", () -> TestConstants.COMMONS_USER_AGENT);
        registry.add("roamplan.commons.allowed-licences", () -> TestConstants.COMMONS_LICENCES_SETTING);
        registry.add("roamplan.commons.wikipedia-api-url", StubCommons::wikipediaApiUrl);
    }

    protected static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER).build();

    @LocalServerPort
    protected int port;

    protected record Response(int status, JsonNode body, Map<String, java.util.List<String>> headers) {
    }

    protected Response get(String path, String... headers) {
        return send("GET", path, null, headers);
    }

    protected Response post(String path, Object body, String... headers) {
        return send("POST", path, body, headers);
    }

    protected Response put(String path, Object body, String... headers) {
        return send("PUT", path, body, headers);
    }

    protected Response delete(String path, String... headers) {
        return send("DELETE", path, null, headers);
    }

    protected Response options(String path, String... headers) {
        return send("OPTIONS", path, null, headers);
    }

    private static boolean isJson(HttpResponse<String> response) {
        return !response.body().isBlank() && response.headers().firstValue("content-type")
                .map(t -> t.contains("json")).orElse(false);
    }

    private Response send(String method, String path, Object body, String... headers) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        for (int i = 0; i + 1 < headers.length; i += 2) {
            request.header(headers[i], headers[i + 1]);
        }
        try {
            HttpResponse<String> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json = isJson(response) ? JSON.readTree(response.body()) : null;
            return new Response(response.statusCode(), json, response.headers().map());
        } catch (IOException e) {
            throw new IllegalStateException(method + " " + path + " failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}

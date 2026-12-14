package com.roamplan;

import static com.roamplan.TestConstants.COMMONS_FILE_PAGES;
import static com.roamplan.TestConstants.COMMONS_IMAGES;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import tools.jackson.databind.json.JsonMapper;

/**
 * A minimal Wikimedia Commons API for integration tests: answers imageinfo queries for the files named in
 * {@link TestConstants}, shaped like the real answers (HTML metadata, tracking query strings, "missing" pages).
 */
public final class StubCommons {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> TITLES_ASKED = new CopyOnWriteArrayList<>();
    private static final List<String> USER_AGENTS = new CopyOnWriteArrayList<>();
    private static final HttpServer SERVER = start();

    private StubCommons() {
    }

    public static String apiUrl() {
        return "http://127.0.0.1:" + SERVER.getAddress().getPort() + "/w/api.php";
    }

    /** File titles looked up so far, in order. */
    public static List<String> titlesAsked() {
        return List.copyOf(TITLES_ASKED);
    }

    public static List<String> userAgents() {
        return List.copyOf(USER_AGENTS);
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/w/api.php", exchange -> {
                String title = param(exchange.getRequestURI().getRawQuery(), "titles");
                TITLES_ASKED.add(title);
                USER_AGENTS.add(exchange.getRequestHeaders().getFirst("User-Agent"));
                int status = TestConstants.FAILING_FILE.equals(title) ? 500 : 200;
                byte[] body = status == 200 ? JSON.writeValueAsBytes(answer(title)) : new byte[0];
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
                if (body.length > 0) {
                    exchange.getResponseBody().write(body);
                }
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, Object> answer(String title) {
        Map<String, Object> page = switch (title) {
            case TestConstants.FREE_PHOTO -> file(title, "image/jpeg", 2000, TestConstants.FREE_LICENCE, null,
                    "No machine-readable author provided. <a href=\"//x.example.test/User:T\">"
                            + TestConstants.PHOTO_AUTHOR + "</a> assumed (based on copyright claims).",
                    "<p>" + TestConstants.PHOTO_DESCRIPTION + " &amp; its pool</p>");
            case TestConstants.SECOND_FREE_PHOTO -> file(title, "image/png", 1200, "CC0", null, "", "");
            case TestConstants.NON_FREE_PHOTO -> file(title, "image/jpeg", 2000, TestConstants.NON_FREE_LICENCE,
                    "true", "Someone", "");
            case TestConstants.TINY_PHOTO -> file(title, "image/jpeg", 300, "CC0", null, "Someone", "");
            case TestConstants.DRAWING -> file(title, "image/svg+xml", 2000, "CC0", null, "Someone", "");
            default -> Map.of("ns", 6, "title", title, "missing", true);
        };
        return Map.of("batchcomplete", true, "query", Map.of("pages", List.of(page)));
    }

    private static Map<String, Object> file(String title, String mime, int width, String licence, String nonFree,
                                            String artist, String description) {
        String name = title.substring(5).replace(' ', '_');
        Map<String, Object> meta = new java.util.HashMap<>();
        meta.put("LicenseShortName", Map.of("value", licence));
        meta.put("Artist", Map.of("value", artist));
        meta.put("ImageDescription", Map.of("value", description));
        if (nonFree != null) {
            meta.put("NonFree", Map.of("value", nonFree));
        }
        return Map.of("ns", 6, "title", title, "imageinfo", List.of(Map.of(
                "width", width, "mime", mime,
                "thumburl", COMMONS_IMAGES + name + "/960px-" + name + "?utm_source=test",
                "url", COMMONS_IMAGES.replace("/thumb/", "/") + name + "?utm_source=test",
                "descriptionurl", COMMONS_FILE_PAGES + "File:" + name,
                "extmetadata", meta)));
    }

    private static String param(String rawQuery, String name) {
        for (String pair : rawQuery == null ? new String[0] : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return "";
    }
}

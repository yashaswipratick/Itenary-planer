package com.roamplan.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Resolves the Astra DB application token without it ever appearing in configuration:
 * either directly (e.g. a secret environment variable) or from a file — the JSON file Astra
 * offers for download ({@code {"token": "AstraCS:..."}}) or a plain-text file holding only the token.
 *
 * <p>Error messages name the file but never include its contents.
 */
final class AstraToken {

    private static final String PREFIX = "AstraCS:";

    private AstraToken() {
    }

    static String resolve(String token, String tokenFile) {
        if (token != null && !token.isBlank()) {
            return check(token.strip(), "the configured token");
        }
        if (tokenFile == null || tokenFile.isBlank()) {
            throw new IllegalStateException(
                    "Astra DB needs a token: set roamplan.astra.token-file (ASTRA_TOKEN_FILE) or roamplan.astra.token (ASTRA_TOKEN)");
        }
        Path path = Path.of(tokenFile);
        String content;
        try {
            content = Files.readString(path, StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new IllegalStateException("Astra token file not readable: " + path);
        }
        if (content.startsWith("{")) {
            try {
                JsonNode node = JsonMapper.builder().build().readTree(content).get("token");
                content = node == null ? "" : node.asString().strip();
            } catch (JacksonException e) {
                throw new IllegalStateException("Astra token file is not valid JSON: " + path);
            }
        }
        return check(content, "token file " + path);
    }

    private static String check(String token, String source) {
        if (!token.startsWith(PREFIX)) {
            throw new IllegalStateException("No Astra application token (AstraCS:...) found in " + source);
        }
        return token;
    }
}

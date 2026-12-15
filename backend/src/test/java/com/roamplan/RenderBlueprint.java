package com.roamplan;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.Yaml;

/**
 * Reads the Render Blueprint (../render.yaml) and binds settings the way the application does, so tests can check
 * that production values are valid and match the application.yml defaults.
 */
public final class RenderBlueprint {

    private RenderBlueprint() {
    }

    /** Environment variables render.yaml sets to a value, for keys starting with {@code prefix}. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> values(String prefix) {
        Map<String, Object> env = new LinkedHashMap<>();
        try (Reader in = Files.newBufferedReader(Path.of("..", "render.yaml"))) {
            Map<String, Object> blueprint = new Yaml().load(in);
            for (Map<String, Object> service : (List<Map<String, Object>>) blueprint.get("services")) {
                for (Map<String, Object> v : (List<Map<String, Object>>) service.get("envVars")) {
                    String key = String.valueOf(v.get("key"));
                    if (key.startsWith(prefix) && v.containsKey("value")) {
                        env.put(key, String.valueOf(v.get("value")));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return env;
    }

    /** Binds {@code prefix} from application.yml, with {@code env} (if any) overriding it like real env vars. */
    public static <T> T bind(String prefix, Class<T> type, Map<String, Object> env) {
        StandardEnvironment environment = new StandardEnvironment();
        if (env != null && !env.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource("render", env));
        }
        try {
            new YamlPropertySourceLoader().load("app", new ClassPathResource("application.yml"))
                    .forEach(environment.getPropertySources()::addLast);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Binder.get(environment).bind(prefix, type).get();
    }
}

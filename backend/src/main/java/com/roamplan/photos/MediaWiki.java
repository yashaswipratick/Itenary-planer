package com.roamplan.photos;

import com.roamplan.common.UpstreamException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** GET requests to a MediaWiki action API (Commons, Wikipedia), identified by the configured user agent. */
@Component
class MediaWiki {

    private static final Logger log = LoggerFactory.getLogger(MediaWiki.class);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private final JsonMapper json = JsonMapper.builder().build();
    private final CommonsProperties props;

    MediaWiki(CommonsProperties props) {
        this.props = props;
    }

    /** Runs an action=query request; outages and non-200 answers become 502s. */
    JsonNode query(String apiUrl, Map<String, String> params) {
        UriComponentsBuilder b = UriComponentsBuilder.fromUriString(apiUrl)
                .queryParam("action", "query").queryParam("format", "json").queryParam("formatversion", "2");
        params.forEach(b::queryParam);
        URI uri = b.encode().build().toUri();
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("User-Agent", props.userAgent()).header("Api-User-Agent", props.userAgent()).GET().build();
        try {
            HttpResponse<String> res = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                throw new UpstreamException("Wikimedia answered " + res.statusCode() + "; try again shortly");
            }
            return json.readTree(res.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UpstreamException("Interrupted while asking Wikimedia");
        } catch (UpstreamException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Wikimedia request failed: {}", e.toString());
            throw new UpstreamException("Could not reach Wikimedia; try again shortly");
        }
    }
}

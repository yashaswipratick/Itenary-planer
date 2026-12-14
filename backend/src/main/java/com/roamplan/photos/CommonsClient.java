package com.roamplan.photos;

import com.roamplan.catalog.Photo;
import com.roamplan.common.UnavailableException;
import com.roamplan.common.UpstreamException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Looks a file up on Wikimedia Commons and turns it into a {@link Photo} with its author and licence.
 * Only freely licensed photos (see {@link CommonsProperties#allowedLicences()}) of a usable size are accepted.
 */
@Component
@EnableConfigurationProperties(CommonsProperties.class)
public class CommonsClient {

    static final int THUMB_WIDTH = 960;
    static final int MIN_WIDTH = 600;
    private static final Set<String> MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Logger log = LoggerFactory.getLogger(CommonsClient.class);

    private final CommonsProperties props;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private final JsonMapper json = JsonMapper.builder().build();

    public CommonsClient(CommonsProperties props) {
        this.props = props;
        if (props.enabled()) {
            log.info("Photo lookup on Wikimedia Commons enabled ({} accepted licences)", props.allowedLicences().size());
        } else {
            log.warn("Photo lookup disabled; missing settings: {}", String.join(", ", props.missingSettings()));
        }
    }

    /** The photo a link points to. Bad links, missing files and refused licences are 400s; outages are 502s. */
    public Photo lookup(String link) {
        if (!props.enabled()) {
            throw new UnavailableException("Adding photos is not configured on this server");
        }
        String title = CommonsLinks.fileTitle(link);
        JsonNode page = query(title).path("query").path("pages").path(0);
        JsonNode info = page.path("imageinfo").path(0);
        if (page.isMissingNode() || page.path("missing").asBoolean(false) || page.path("invalid").asBoolean(false)
                || info.isMissingNode()) {
            throw new IllegalArgumentException("Wikimedia Commons has no file named “" + title.substring(5) + "”");
        }
        JsonNode meta = info.path("extmetadata");
        String licence = meta.path("LicenseShortName").path("value").asString("").strip();
        if (!CommonsLinks.licenceAccepted(licence, meta.path("NonFree").path("value").asString(""),
                props.allowedLicences())) {
            throw new IllegalArgumentException("This file's licence (" + (licence.isEmpty() ? "unknown" : licence)
                    + ") is not a free licence the site accepts");
        }
        if (!MIME_TYPES.contains(info.path("mime").asString(""))) {
            throw new IllegalArgumentException("Only photos can be added (JPEG, PNG or WebP)");
        }
        if (info.path("width").asInt(0) < MIN_WIDTH) {
            throw new IllegalArgumentException("This image is too small; use one at least " + MIN_WIDTH + " pixels wide");
        }
        String url = CommonsLinks.withoutQuery(info.path("thumburl").asString(info.path("url").asString("")));
        String sourceUrl = CommonsLinks.withoutQuery(info.path("descriptionurl").asString(""));
        if (!url.startsWith("https://") || !sourceUrl.startsWith("https://")) {
            throw new UpstreamException("Wikimedia Commons returned an unexpected answer");
        }
        String caption = CommonsLinks.plainText(meta.path("ImageDescription").path("value").asString(""), 200);
        if (caption.length() < 8) {
            String name = page.path("title").asString(title).substring(5);
            caption = CommonsLinks.plainText(name.replaceFirst("\\.[A-Za-z0-9]+$", ""), 200);
        }
        return new Photo(url, caption, CommonsLinks.credit(meta.path("Artist").path("value").asString("")), licence,
                sourceUrl);
    }

    private JsonNode query(String title) {
        URI uri = UriComponentsBuilder.fromUriString(props.apiUrl())
                .queryParam("action", "query").queryParam("format", "json").queryParam("formatversion", "2")
                .queryParam("redirects", "1").queryParam("prop", "imageinfo")
                .queryParam("iiprop", "url|extmetadata|size|mime").queryParam("iiurlwidth", THUMB_WIDTH)
                .queryParam("iiextmetadatafilter", "LicenseShortName|Artist|ImageDescription|NonFree")
                .queryParam("iiextmetadatalanguage", "en").queryParam("titles", title)
                .encode().build().toUri();
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("User-Agent", props.userAgent()).header("Api-User-Agent", props.userAgent()).GET().build();
        try {
            HttpResponse<String> res = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                throw new UpstreamException("Wikimedia Commons answered " + res.statusCode() + "; try again shortly");
            }
            return json.readTree(res.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UpstreamException("Interrupted while asking Wikimedia Commons");
        } catch (UpstreamException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Commons lookup failed: {}", e.toString());
            throw new UpstreamException("Could not reach Wikimedia Commons; try again shortly");
        }
    }
}

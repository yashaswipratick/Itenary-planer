package com.roamplan.photos;

import com.roamplan.catalog.Photo;
import com.roamplan.common.UnavailableException;
import com.roamplan.common.UpstreamException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Looks files up on Wikimedia Commons and turns them into {@link Photo}s with their author and licence.
 * Only freely licensed photos (see {@link CommonsProperties#allowedLicences()}) of a usable size are accepted.
 */
@Component
@EnableConfigurationProperties(CommonsProperties.class)
public class CommonsClient {

    static final int THUMB_WIDTH = 960;
    static final int MIN_WIDTH = 600;
    /** Most titles per imageinfo request (the API's limit for ordinary clients is 50). */
    static final int BATCH = 50;
    private static final Set<String> MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Logger log = LoggerFactory.getLogger(CommonsClient.class);

    private final CommonsProperties props;
    private final MediaWiki wiki;

    public CommonsClient(CommonsProperties props, MediaWiki wiki) {
        this.props = props;
        this.wiki = wiki;
        if (props.enabled()) {
            log.info("Photo lookup on Wikimedia Commons enabled ({} accepted licences)", props.allowedLicences().size());
        } else {
            log.warn("Photo lookup disabled; missing settings: {}", String.join(", ", props.missingSettings()));
        }
    }

    /** The photo a link points to. Bad links, missing files and refused licences are 400s; outages are 502s. */
    public Photo lookup(String link) {
        requireEnabled();
        String title = CommonsLinks.fileTitle(link);
        JsonNode page = imageInfo(List.of(title)).path("query").path("pages").path(0);
        return toPhoto(page, title);
    }

    /** The acceptable photos among these file titles, by title, in the order given; anything refused is left out. */
    public Map<String, Photo> photos(List<String> titles) {
        requireEnabled();
        Map<String, Photo> found = new LinkedHashMap<>();
        for (int i = 0; i < titles.size(); i += BATCH) {
            List<String> batch = titles.subList(i, Math.min(titles.size(), i + BATCH));
            JsonNode query = imageInfo(batch).path("query");
            Map<String, String> renamed = new LinkedHashMap<>(); // normalized and redirected titles
            for (String key : List.of("normalized", "redirects")) {
                for (JsonNode n : query.path(key)) {
                    renamed.put(n.path("from").asString(""), n.path("to").asString(""));
                }
            }
            Map<String, JsonNode> pages = new LinkedHashMap<>();
            for (JsonNode page : query.path("pages")) {
                pages.put(page.path("title").asString(""), page);
            }
            for (String title : batch) {
                String t = title;
                while (renamed.containsKey(t) && !renamed.get(t).equals(t)) {
                    t = renamed.get(t);
                }
                JsonNode page = pages.get(t);
                if (page == null) {
                    continue;
                }
                try {
                    found.putIfAbsent(title, toPhoto(page, title));
                } catch (IllegalArgumentException refused) {
                    // not free, not a photo, too small or missing: not a candidate
                }
            }
        }
        return found;
    }

    /** Commons file titles found by a full-text search of file pages. */
    public List<String> search(String text, int limit) {
        requireEnabled();
        JsonNode res = wiki.query(props.apiUrl(), Map.of("list", "search", "srnamespace", "6",
                "srlimit", String.valueOf(limit), "srsearch", text));
        List<String> titles = new ArrayList<>();
        res.path("query").path("search").forEach(s -> titles.add(s.path("title").asString("")));
        return titles;
    }

    public boolean enabled() {
        return props.enabled();
    }

    private void requireEnabled() {
        if (!props.enabled()) {
            throw new UnavailableException("Adding photos is not configured on this server");
        }
    }

    private JsonNode imageInfo(List<String> titles) {
        return wiki.query(props.apiUrl(), Map.of("redirects", "1", "prop", "imageinfo",
                "iiprop", "url|extmetadata|size|mime", "iiurlwidth", String.valueOf(THUMB_WIDTH),
                "iiextmetadatafilter", "LicenseShortName|Artist|ImageDescription|NonFree",
                "iiextmetadatalanguage", "en", "titles", String.join("|", titles)));
    }

    private Photo toPhoto(JsonNode page, String title) {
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
}

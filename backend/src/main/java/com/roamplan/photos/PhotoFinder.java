package com.roamplan.photos;

import com.roamplan.catalog.Photo;
import com.roamplan.common.UpstreamException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * "Find photos": candidate photos for a place or destination, for an admin to pick from. Nothing is saved here.
 * Sources, best first: the main image of its Wikipedia article, the article's other images, then a Commons search
 * by name. Every candidate passes the same checks as a pasted link (free licence, a photo, large enough).
 */
@Component
@EnableConfigurationProperties(PhotoFinderProperties.class)
public class PhotoFinder {

    public static final String LEAD_IMAGE = "Wikipedia article's main image";
    public static final String ARTICLE = "Wikipedia article";
    public static final String SEARCH = "Commons search";

    private static final Logger log = LoggerFactory.getLogger(PhotoFinder.class);

    public record Suggestion(Photo photo, String foundIn) {
    }

    private final CommonsClient commons;
    private final MediaWiki wiki;
    private final CommonsProperties props;
    private final PhotoFinderProperties tuning;
    private final Pattern skip;
    private final Set<String> generic;

    public PhotoFinder(CommonsClient commons, MediaWiki wiki, CommonsProperties props, PhotoFinderProperties tuning) {
        this.commons = commons;
        this.wiki = wiki;
        this.props = props;
        this.tuning = tuning;
        this.skip = tuning.skipPattern();
        this.generic = tuning.genericWordSet();
    }

    /**
     * @param name       the place or destination name
     * @param context    words that narrow a Wikipedia search, e.g. the destination's name
     * @param articleUrl a Wikipedia article already linked from the entry (its history source), if any
     * @param have       source URLs of photos it already has; these are not suggested again
     */
    public List<Suggestion> find(String name, String context, String articleUrl, Collection<String> have) {
        List<String> tokens = tokens(name, generic);
        Map<String, String> candidates = new LinkedHashMap<>(); // file title -> where it was found
        if (!props.wikipediaApiUrl().isEmpty()) {
            try {
                fromWikipedia(name, context, articleUrl, tokens, candidates);
            } catch (UpstreamException e) {
                log.warn("Wikipedia unavailable for photo suggestions: {}", e.getMessage());
            }
        }
        int before = candidates.size();
        searchCommons(stripBrackets(name), tokens, candidates);
        String distinctive = String.join(" ", tokens);
        if (candidates.size() == before && !distinctive.equalsIgnoreCase(stripBrackets(name))) {
            searchCommons(distinctive, tokens, candidates); // e.g. "Kabbe Betta View" -> "kabbe betta"
        }
        Set<String> owned = new HashSet<>();
        for (String url : have) {
            try {
                owned.add(CommonsLinks.fileTitle(url));
            } catch (IllegalArgumentException ignored) {
                // not a Commons link
            }
        }
        List<String> titles = candidates.keySet().stream().filter(t -> !owned.contains(normalise(t)))
                .limit(tuning.maxCandidates()).toList();
        List<Suggestion> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Map.Entry<String, Photo> e : commons.photos(titles).entrySet()) {
            Photo photo = e.getValue();
            if (out.size() < tuning.maxSuggestions() && seen.add(photo.sourceUrl())
                    && have.stream().noneMatch(h -> CommonsLinks.sameFile(h, photo.sourceUrl()))) {
                out.add(new Suggestion(photo, candidates.get(e.getKey())));
            }
        }
        return out;
    }

    private void searchCommons(String text, List<String> tokens, Map<String, String> candidates) {
        if (text.isBlank()) {
            return;
        }
        for (String title : commons.search(text, tuning.searchLimit())) {
            if (mentions(title, tokens) && !skipped(title, skip)) {
                candidates.putIfAbsent(normalise(title), SEARCH);
            }
        }
    }

    private void fromWikipedia(String name, String context, String articleUrl, List<String> tokens,
                               Map<String, String> candidates) {
        String article = articleTitle(articleUrl);
        if (article == null || !mentions(article, tokens)) {
            article = null;
            JsonNode found = wiki.query(props.wikipediaApiUrl(), Map.of("list", "search", "srlimit", "3",
                    "srsearch", (stripBrackets(name) + " " + stripBrackets(context == null ? "" : context)).strip()));
            for (JsonNode hit : found.path("query").path("search")) {
                String title = hit.path("title").asString("");
                if (mentions(title, tokens)) {
                    article = title;
                    break;
                }
            }
        }
        if (article == null) {
            return;
        }
        JsonNode page = wiki.query(props.wikipediaApiUrl(), Map.of("redirects", "1", "prop", "pageprops|images",
                "ppprop", "page_image_free", "imlimit", "50", "titles", article)).path("query").path("pages").path(0);
        String lead = page.path("pageprops").path("page_image_free").asString("");
        if (!lead.isEmpty()) {
            candidates.putIfAbsent(normalise("File:" + lead), LEAD_IMAGE);
        }
        for (JsonNode image : page.path("images")) {
            String title = image.path("title").asString("");
            if (!title.isEmpty() && !skipped(title, skip)) {
                candidates.putIfAbsent(normalise(title), ARTICLE);
            }
        }
    }

    /** Is this file name one that is rarely a photo of the place (a map, a logo...)? */
    static boolean skipped(String title, Pattern skip) {
        return skip != null && skip.matcher(title).find();
    }

    /** "Abbey Falls (Coorg)" -> [abbey, coorg]: distinctive words of a name; every word if none is distinctive. */
    static List<String> tokens(String name, Set<String> generic) {
        List<String> all = Arrays.stream((name == null ? "" : name).toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() >= 4).distinct().toList();
        List<String> distinctive = all.stream().filter(w -> !generic.contains(w)).toList();
        return distinctive.isEmpty() ? all : distinctive;
    }

    /** Does a title mention the place? With no usable words in the name, anything goes. */
    static boolean mentions(String title, List<String> tokens) {
        String t = " " + title.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ") + " ";
        return tokens.isEmpty() || tokens.stream().anyMatch(w -> t.contains(" " + w + " "));
    }

    /** The article title from a Wikipedia link (".../wiki/Abbey_Falls" -> "Abbey Falls"), or null. */
    static String articleTitle(String url) {
        if (url == null) {
            return null;
        }
        int i = url.indexOf("/wiki/");
        if (i < 0) {
            return null;
        }
        String title = url.substring(i + 6).split("[?#]", 2)[0];
        title = URLDecoder.decode(title.replace("+", "%2B"), StandardCharsets.UTF_8).replace('_', ' ').strip();
        return title.isEmpty() || title.contains(":") ? null : title;
    }

    private static String stripBrackets(String s) {
        return s.replaceAll("\\([^)]*\\)", " ").replaceAll("\\s+", " ").strip();
    }

    private static String normalise(String title) {
        try {
            return CommonsLinks.fileTitle(title);
        } catch (IllegalArgumentException e) {
            return title;
        }
    }
}

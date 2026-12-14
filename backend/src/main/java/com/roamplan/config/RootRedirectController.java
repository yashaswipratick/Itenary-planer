package com.roamplan.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The API has no page of its own: send people who open its root URL to the website instead of a 404.
 * A temporary (302) redirect, so browsers don't cache it if the site moves. Not configured = 404.
 */
@RestController
public class RootRedirectController {

    /** Null when roamplan.site-url is not configured: then "/" is a plain 404. */
    private final URI siteUrl;

    public RootRedirectController(@Value("${roamplan.site-url:}") String siteUrl) {
        this.siteUrl = siteUrl == null || siteUrl.isBlank() ? null : parse(siteUrl);
    }

    @GetMapping("/")
    public ResponseEntity<Void> root() {
        if (siteUrl == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, siteUrl.toString()).build();
    }

    static URI parse(String value) {
        URI uri;
        try {
            uri = URI.create(value == null ? "" : value.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("roamplan.site-url is not a valid URL: " + value, e);
        }
        if (!("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) || uri.getHost() == null) {
            throw new IllegalArgumentException("roamplan.site-url must be an absolute http(s) URL (was '" + value + "')");
        }
        return uri;
    }
}

package com.roamplan.photos;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure helpers for Commons links and metadata: no network, so they are unit-tested directly. */
public final class CommonsLinks {

    private static final Pattern FILE_PREFIX = Pattern.compile("(?i)(?:^|[/:=#])(?:File|Image):");
    private static final Pattern FILE_PATH = Pattern.compile("(?i)Special:FilePath/([^?#]+)");
    /** Upload URLs: .../commons/a/ab/Name.jpg or .../commons/thumb/a/ab/Name.jpg/960px-Name.jpg */
    private static final Pattern UPLOAD_PATH = Pattern.compile("/([0-9a-f])/(\\1[0-9a-f])/([^/?#]+)");
    private static final Pattern HAS_EXTENSION = Pattern.compile("\\.[A-Za-z0-9]{2,5}$");
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern NO_MACHINE_AUTHOR = Pattern.compile(
            "(?is)^No machine-readable author provided\\.\\s*(.*?)\\s*assumed \\(based on copyright claims\\)\\.?$");

    private CommonsLinks() {
    }

    /**
     * The Commons file title ("File:Abbey Falls.jpg") from what an admin pastes: a file page link, a Wikipedia
     * "#/media/File:" link, a Special:FilePath link, an image (upload or thumbnail) URL, or the file name itself.
     */
    public static String fileTitle(String link) {
        String s = link == null ? "" : link.strip();
        String name = null;
        Matcher m = FILE_PREFIX.matcher(s);
        int start = -1;
        boolean queryValue = false;
        while (m.find()) {
            start = m.end(); // the last "File:" wins, e.g. an article link ending in #/media/File:...
            queryValue = s.charAt(m.start()) == '=';
        }
        if (start >= 0) {
            name = cut(s.substring(start));
            if (queryValue && name.contains("&")) {
                name = name.substring(0, name.indexOf('&')); // ...index.php?title=File:X.jpg&oldid=1
            }
        } else if ((m = FILE_PATH.matcher(s)).find()) {
            name = m.group(1);
        } else if ((m = UPLOAD_PATH.matcher(s)).find()) {
            name = m.group(3);
        } else if (!s.contains("/") && !s.contains(":")) {
            name = s;
        }
        if (name != null) {
            name = decode(name).replace('_', ' ').strip();
        }
        if (name == null || name.isEmpty() || name.length() > 240 || !HAS_EXTENSION.matcher(name).find()) {
            throw new IllegalArgumentException(
                    "Paste a Wikimedia Commons file link (…/wiki/File:…), an image link, or a file name");
        }
        return "File:" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** The same file? Compares the titles that two links point to; unparseable links never match. */
    public static boolean sameFile(String a, String b) {
        try {
            return fileTitle(a).equals(fileTitle(b));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Is the licence accepted? {@code nonFree} is Commons' own flag; the name must start with an allowed one. */
    public static boolean licenceAccepted(String shortName, String nonFree, List<String> allowed) {
        if (shortName == null || shortName.isBlank() || "true".equalsIgnoreCase(nonFree == null ? "" : nonFree.strip())) {
            return false;
        }
        String name = shortName.strip().toLowerCase(Locale.ROOT);
        return allowed.stream().map(a -> a.toLowerCase(Locale.ROOT)).anyMatch(name::startsWith);
    }

    /** Commons metadata is HTML: keep the text, collapse whitespace, cap the length. */
    public static String plainText(String html, int max) {
        if (html == null) {
            return "";
        }
        String text = TAG.matcher(html).replaceAll(" ")
                .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&#039;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
                .replaceAll("\\s+", " ").strip();
        return text.length() <= max ? text : text.substring(0, max - 1).strip() + "…";
    }

    /** The author as Commons shows it, minus its "no machine-readable author" boilerplate. */
    public static String credit(String artistHtml) {
        String text = plainText(artistHtml, 400);
        Matcher m = NO_MACHINE_AUTHOR.matcher(text);
        if (m.matches()) {
            text = m.group(1).strip();
        }
        if (text.isEmpty()) {
            return "Unknown author";
        }
        return text.length() <= 120 ? text : text.substring(0, 119).strip() + "…";
    }

    /** A URL without its query string or fragment (Commons appends tracking parameters). */
    public static String withoutQuery(String url) {
        return url == null ? null : cut(url);
    }

    private static String cut(String s) {
        int end = s.length();
        for (char c : new char[] {'?', '#'}) {
            int i = s.indexOf(c);
            if (i >= 0 && i < end) {
                end = i;
            }
        }
        return s.substring(0, end);
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }
}

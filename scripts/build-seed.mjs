#!/usr/bin/env node
/*
 * Builds backend/src/main/resources/seed/catalog.json from the curated legacy catalogue
 * (legacy-static/destinations-data.js), enriched with:
 *   - history: the "History" section (or the lead section) of the place's Wikipedia article
 *   - photos:  up to 4 freely licensed images from Wikimedia Commons, with author + licence
 *
 * Usage:  node scripts/build-seed.mjs            (fetches from Wikipedia/Commons)
 *         node scripts/build-seed.mjs --offline  (no network; history/photos left empty)
 *
 * Re-run whenever the curated data changes. Review the output before committing:
 * images found by search (places without an article) are flagged with "source":"commons-search".
 */
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const OUT = path.join(ROOT, "backend/src/main/resources/seed/catalog.json");
const OFFLINE = process.argv.includes("--offline");
const UA = "RoamPlanSeedBuilder/1.0 (catalogue seed script)";
const MAX_PHOTOS = 4;

const ctx = { window: {} };
vm.runInNewContext(fs.readFileSync(path.join(ROOT, "legacy-static/destinations-data.js"), "utf8"), ctx);
const legacy = ctx.window.ROAMPLANDATA;

/* ---------- destinations (top-level trip targets) ---------- */
const destinations = [
  {
    id: "coorg",
    name: "Coorg (Kodagu)",
    country: "India",
    state: "Karnataka",
    tagline: "Coffee estates, misty hills, waterfalls and Kodava heritage",
    summary:
      "Kodagu, better known as Coorg, is a hill district in the Western Ghats of Karnataka. It is known for coffee and spice plantations, the source of the Kaveri river at Talakaveri, forest waterfalls, Tibetan settlements around Bylakuppe and the distinct culture of the Kodava people.",
    bestTime:
      "October to March for clear, pleasant weather and sightseeing; June to September for monsoon greenery and full waterfalls, with slippery trails and occasional road disruption.",
    wikiTitle: "Kodagu district",
  },
  {
    id: "kerala-border",
    name: "Kerala border escapes (Kannur hills)",
    country: "India",
    state: "Kerala",
    tagline: "Waterfalls and viewpoints just across the Coorg border",
    summary:
      "A small collection of hill viewpoints and waterfalls in the eastern hills of Kannur district, Kerala, that are easy to combine with a southern Coorg trip. They are in Kerala, not part of Coorg itself.",
    bestTime:
      "Post-monsoon (September to January) for flowing waterfalls with safer access; avoid heavy-rain days on hill roads.",
    wikiTitle: "Kannur district",
  },
];
const destinationOf = (p) => (p.state === "Kerala" || p.group.startsWith("Kerala Border") ? "kerala-border" : "coorg");

/* ---------- MediaWiki helpers ---------- */
const CACHE_DIR = path.join(ROOT, "scripts/.seed-cache");
fs.mkdirSync(CACHE_DIR, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let lastCall = 0;

async function api(host, params) {
  const url = `https://${host}/w/api.php?` + new URLSearchParams({ format: "json", formatversion: "2", maxlag: "5", ...params });
  const key = path.join(CACHE_DIR, Buffer.from(url).toString("base64url").slice(-120) + ".json");
  if (fs.existsSync(key)) return JSON.parse(fs.readFileSync(key, "utf8"));
  for (let attempt = 0; attempt < 6; attempt++) {
    const wait = 1200 - (Date.now() - lastCall); // polite pacing: ~1 request/second
    if (wait > 0) await sleep(wait);
    lastCall = Date.now();
    const res = await fetch(url, { headers: { "User-Agent": UA, "Api-User-Agent": UA } });
    if (res.ok) {
      const j = await res.json();
      if (!j.error) { fs.writeFileSync(key, JSON.stringify(j)); return j; }
    }
    const retryAfter = Number(res.headers.get("retry-after")) || 0;
    await sleep(Math.max(retryAfter * 1000, 3000 * 2 ** attempt));
  }
  throw new Error(`Request failed: ${url}`);
}

const stripHtml = (s = "") => s.replace(/<[^>]*>/g, "").replace(/\s+/g, " ").trim();

function pickHistory(plain) {
  if (!plain) return null;
  const sections = plain.split(/\n(?===+ )/);
  const lead = sections[0].trim();
  const hist = sections.find((s) => /^==+ *(History|Historical background|Legend|Legends|Mythology|Background)\b/i.test(s));
  let text = hist ? hist.replace(/^==+[^=]+==+\s*/, "") : lead;
  // drop nested sub-headings, keep the prose; cap to ~4 paragraphs
  text = text.replace(/^==+.*==+$/gm, "").split(/\n+/).map((x) => x.trim()).filter((x) => x.length > 40).slice(0, 4).join("\n\n");
  return text.length > 60 ? text : lead.length > 60 ? lead : null;
}

async function wikiArticle(title) {
  const j = await api("en.wikipedia.org", { action: "query", prop: "extracts|images|info", inprop: "url", explaintext: "1", titles: title, redirects: "1", imlimit: "50" });
  const page = j.query?.pages?.[0];
  if (!page || page.missing) return null;
  return { title: page.title, url: page.fullurl, history: pickHistory(page.extract), images: (page.images || []).map((i) => i.title) };
}

const BAD_IMAGE = /(\.svg$|\.gif$|logo|icon|map|locator|flag|seal|emblem|commons-|wiki|symbol|edit-clear|question_book|ambox|padlock|location|graph|chart|signature|coat_of_arms)/i;

async function imageInfo(fileTitles, source) {
  const titles = fileTitles.filter((t) => !BAD_IMAGE.test(t)).slice(0, 20);
  if (!titles.length) return [];
  const j = await api("commons.wikimedia.org", { action: "query", prop: "imageinfo", iiprop: "url|extmetadata|size|mime", iiurlwidth: "960", titles: titles.join("|") });
  const out = [];
  for (const p of j.query?.pages || []) {
    const ii = p.imageinfo?.[0];
    if (!ii || !/image\/(jpeg|png|webp)/.test(ii.mime) || ii.width < 600) continue;
    const m = ii.extmetadata || {};
    const licence = m.LicenseShortName?.value || "";
    if (!licence || /fair use|non-free/i.test(licence)) continue;
    const fromName = p.title.replace(/^File:/, "").replace(/\.[a-z]+$/i, "").replace(/[_]+/g, " ");
    let caption = stripHtml(m.ImageDescription?.value || "");
    if (!caption || /^this is a photo of/i.test(caption) || caption.length < 8) caption = fromName;
    out.push({
      url: (ii.thumburl || ii.url).split("?")[0],
      caption: caption.slice(0, 200),
      credit: stripHtml(m.Artist?.value || "Unknown author").slice(0, 120),
      license: licence,
      sourceUrl: ii.descriptionurl,
      source,
    });
  }
  // keep the order the article/search gave us
  return out.sort((a, b) => titles.indexOf(a.sourceUrl.split("/wiki/")[1]) - titles.indexOf(b.sourceUrl.split("/wiki/")[1]));
}

/** Commons search results, keeping only files whose name mentions the place (search is fuzzy). */
async function commonsSearch(query, placeName) {
  const j = await api("commons.wikimedia.org", { action: "query", list: "search", srnamespace: "6", srsearch: query, srlimit: "12" });
  const stop = new Set(["the", "of", "and", "view", "falls", "waterfalls", "hills", "temple", "coorg", "kodagu", "local", "listing", "trek", "tour"]);
  const tokens = placeName.toLowerCase().replace(/\(.*?\)/g, " ").split(/[^a-z]+/).filter((t) => t.length > 3 && !stop.has(t));
  return (j.query?.search || []).map((s) => s.title)
    .filter((t) => tokens.some((tok) => t.toLowerCase().replace(/[^a-z]+/g, " ").includes(tok)));
}

/* ---------- build ---------- */
const places = [];
for (const p of legacy.places) {
  const place = {
    id: p.id,
    destinationId: destinationOf(p),
    name: p.name,
    area: p.city,
    circuit: p.group,
    tags: p.tag.split("·").map((t) => t.trim()).filter(Boolean),
    crowd: p.crowd,
    duration: p.duration,
    overview: p.overview,
    whyFamous: p.why,
    bestTime: p.bestTime,
    history: null,
    historySourceUrl: null,
    notes: p.notes,
    mapQuery: p.mapQuery,
    officialUrl: p.officialUrl || null,
    nearby: p.nearby || [],
    photos: [],
  };
  if (!OFFLINE) {
    try {
      let files = [];
      let source = "wikipedia-article";
      if (p.wikiTitle) {
        const art = await wikiArticle(p.wikiTitle);
        if (art) {
          place.history = art.history;
          place.historySourceUrl = art.url;
          files = art.images;
        }
      }
      let photos = await imageInfo(files, source);
      if (photos.length < 3) {
        const q = `${p.name.replace(/\(.*?\)/g, "").trim()} ${destinationOf(p) === "coorg" ? "Kodagu" : "Kannur"}`;
        const more = await imageInfo(await commonsSearch(q, p.name), "commons-search");
        const seen = new Set(photos.map((x) => x.url));
        photos = photos.concat(more.filter((x) => !seen.has(x.url)));
      }
      place.photos = photos.slice(0, MAX_PHOTOS);
      console.log(`${p.id.padEnd(34)} history:${place.history ? "yes" : "no "} photos:${place.photos.length}`);
    } catch (e) {
      console.warn(`${p.id}: enrichment failed (${e.message})`);
    }
  }
  places.push(place);
}

for (const d of destinations) {
  d.heroPhoto = null;
  if (!OFFLINE) {
    const art = await wikiArticle(d.wikiTitle);
    d.historySourceUrl = art?.url || null;
  }
  // hero = first photo of the destination's first place that has one
  d.heroPhoto = places.find((p) => p.destinationId === d.id && p.photos.length)?.photos[0] || null;
  delete d.wikiTitle;
}

fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, JSON.stringify({ generatedAt: new Date().toISOString(), destinations, places }, null, 2) + "\n");
console.log(`\nWrote ${places.length} places, ${destinations.length} destinations -> ${path.relative(ROOT, OUT)}`);

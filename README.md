# RoamPlan — Explore places, then plan the trip

RoamPlan is a travel guide plus itinerary planner:

1. **Explore** — every destination lists its places, grouped by area, with 3–4 freely licensed photos, an overview, *why it's famous*, its *history & background*, the *best time to visit* and practical notes.
2. **Plan** — tick the places you like, choose the number of days, and the planner builds a day-by-day schedule (keeping nearby places on the same day, adding travel allowances and a lunch break). Edit times, reorder, move stops between days, add custom stops, then save.
3. **Travel** — view the saved itinerary, open each day's route in Google Maps, tick off places as you visit them, and share a read-only link.

## Architecture

```
frontend/        React 19 + TypeScript + Vite      (http://localhost:5173)
backend/         Java 21 · Spring Boot 4.2 · Spring Data Cassandra   (http://localhost:8080)
Cassandra 5      local persistence (keyspace "roamplan", created automatically)
scripts/         build-seed.mjs — builds the catalogue seed from curated data + Wikipedia/Commons
legacy-static/   the original static GitHub Pages site (still deployed by .github/workflows/pages.yml)
```

The browser talks only to the API; the API reads and writes Cassandra. In development Vite proxies `/api` to `:8080`, so no CORS setup is needed.

## Run it locally

Prerequisites: Java 21+, Node 20+, and Cassandra listening on `127.0.0.1:9042`.

```bash
# 1. Cassandra — either the Homebrew install …
brew services start cassandra
#    … or Docker (stop the Homebrew one first; both use port 9042)
docker compose up -d cassandra

# 2. API (creates the keyspace/tables and loads the catalogue on start-up)
cd backend && ./mvnw spring-boot:run

# 3. Web app (in another terminal)
cd frontend && npm install && npm run dev
# open http://localhost:5173
```

Type-check and build the frontend with `cd frontend && npm run build`. Backend tests:

```bash
cd backend
./mvnw test     # unit tests only (seconds, no Docker)
./mvnw verify   # + integration tests (*IT.java): the whole API against a real Cassandra 5 in Docker (~40 s)
```

The integration tests start Cassandra with [Testcontainers](https://testcontainers.com), so they need a running Docker. CI runs `./mvnw verify` on every push and pull request. With **Colima** instead of Docker Desktop, point Testcontainers at Colima's socket first:

```bash
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

### Configuration (environment variables)

| Variable | Default | Purpose |
| --- | --- | --- |
| `CASSANDRA_CONTACT_POINTS` | `127.0.0.1:9042` | Cassandra host(s) |
| `CASSANDRA_DC` | `datacenter1` | Local datacenter name |
| `CASSANDRA_KEYSPACE` | `roamplan` | Keyspace (auto-created) |
| `SPRING_CASSANDRA_USERNAME` / `SPRING_CASSANDRA_PASSWORD` | — | Credentials for a secured cluster |
| `ASTRA_SECURE_BUNDLE` + `ASTRA_TOKEN_FILE` | — | Use DataStax Astra DB: path to the secure connect bundle + path to the token file. `ASTRA_TOKEN` (the value) also works but is not recommended. |
| `ROAMPLAN_SEED_MODE` | `sync` | `sync`: apply the seed when `catalog.json` changed, never overwriting rows edited in the database. `if-empty`, `force` (overwrite edits; local only) or `off`. The old value `upsert` means `sync`. |
| `ROAMPLAN_CORS_ORIGINS` | empty | Allowed browser origins when the web app is on another host (empty = same-origin only) |
| `PORT` | `8080` | API port |
| `ROAMPLAN_GOOGLE_CLIENT_ID`, `ROAMPLAN_ADMIN_EMAILS`, `ROAMPLAN_GOOGLE_JWK_SET_URI`, `ROAMPLAN_GOOGLE_ISSUERS` | empty | Admin sign-in; all four required, otherwise admin is disabled |
| `VITE_GOOGLE_CLIENT_ID`, `VITE_GOOGLE_GSI_CLIENT_URL` (frontend) | empty | Admin sign-in button on `/admin` |
| `ROAMPLAN_COMMONS_API_URL`, `ROAMPLAN_COMMONS_USER_AGENT`, `ROAMPLAN_COMMONS_LICENCES` | empty | Photo lookup on Wikimedia Commons: the API endpoint, a user agent naming the app and a contact URL, and accepted licence prefixes (comma-separated); all three required to add photos; `ROAMPLAN_WIKIPEDIA_API_URL` (optional) lets **Find photos** read Wikipedia articles |
| `ROAMPLAN_PHOTO_FINDER_MAX_SUGGESTIONS`, `ROAMPLAN_PHOTO_FINDER_MAX_CANDIDATES`, `ROAMPLAN_PHOTO_FINDER_SEARCH_LIMIT`, `ROAMPLAN_PHOTO_FINDER_SKIP_FILES`, `ROAMPLAN_PHOTO_FINDER_GENERIC_WORDS` | see `application.yml` | Tuning of **Find photos**: photos shown, files checked, search results read, file names to skip (regular expression) and words too common to identify a place (comma-separated). Invalid values stop startup. Production values are set in `render.yaml` on every deploy (a test keeps them equal to `application.yml`). |
| `ROAMPLAN_HISTORY_RETENTION_DAYS` | `365` | Days an edit-history entry is kept (0 = forever); also set in `render.yaml` |
| `ROAMPLAN_SITE_URL` | empty | The website; opening the API's root URL redirects here (empty = 404) |
| `VITE_API_BASE` (frontend) | empty | API base URL when not using the dev proxy |

## Data model (Cassandra)

Tables are designed per query (see `backend/src/main/resources/schema.cql`):

| Table | Partition key | Serves |
| --- | --- | --- |
| `destinations` | `id` | destination list / detail |
| `places` | `id` | place detail page, planner lookups |
| `places_by_destination` | `destination_id` (clustered by circuit, name) | browse page — one partition read per destination |
| `itineraries` | `id` | view / edit / share an itinerary |
| `itineraries_by_owner` | `owner_id` | "My trips" |

Photos are a `photo` user-defined type (URL, caption, author, licence, source); itinerary days and stops are nested frozen UDTs.

## API

| Method & path | Description |
| --- | --- |
| `GET /api/destinations` | All destinations |
| `GET /api/destinations/{id}` | One destination |
| `GET /api/destinations/{id}/places?circuit=&q=` | Place cards for a destination (filter by circuit, search) |
| `GET /api/places/{id}` | Full place details + resolved nearby places |
| `GET /api/places?ids=a,b` | Batch lookup |
| `POST /api/itineraries/plan` | Distribute selected places over days (nothing saved) |
| `GET /api/itineraries` | Itineraries owned by the caller (`X-Client-Id`) |
| `POST /api/itineraries` | Create |
| `GET /api/itineraries/{id}` | View (anyone with the id — share links) |
| `PUT /api/itineraries/{id}` · `DELETE /api/itineraries/{id}` | Owner only |
| `GET /api/admin/me` | Admin: who is signed in |
| `GET /api/admin/destinations/{id}/places` · `GET /api/admin/places/{id}` | Admin: places including hidden ones |
| `POST /api/admin/destinations` · `PUT /api/admin/destinations/{id}` | Admin: create / edit a destination |
| `POST /api/admin/places` · `PUT /api/admin/places/{id}` | Admin: create / edit a place (photos unchanged) |
| `PUT /api/admin/places/{id}/visibility` | Admin: hide or show a place |
| `GET /api/admin/content-gaps` | Admin: destinations and places missing photos or sourced history |
| `PUT`/`DELETE /api/admin/{destinations,places}/{id}/accepted-gaps/{photos,history}` | Admin: mark a gap “no free source”, or reopen it |
| `GET /api/admin/changes?limit=` · `GET /api/admin/destinations/{id}/changes` · `GET /api/admin/places/{id}/changes` | Admin: edit history, newest first (limit 1–200, default 50) |
| `POST /api/admin/photos/lookup` | Admin: what a Wikimedia Commons link points to (image, author, licence); saves nothing |
| `PUT /api/admin/places/{id}/photos` | Admin: a place's photos in order; the first is the cover |
| `PUT /api/admin/destinations/{id}/hero-photo` | Admin: set or remove a destination's hero photo |
| `GET /api/admin/places/{id}/photo-suggestions` · `GET /api/admin/destinations/{id}/photo-suggestions` | Admin: "Find photos": free photos from the Wikipedia article and a Commons search that it does not have yet; saves nothing |

**Admin endpoints** need `Authorization: Bearer <ID token>` from an allow-listed account (401 without, 403 if not
allowed). Edits send the `updatedAt` they started from as `expectedUpdatedAt`; if someone saved in between, the API
answers 409 instead of overwriting. Every write records the editor and time, so the seed never overwrites it.
Hidden places stay in the database but are left out of every public endpoint and cannot be planned.

**Content gaps:** the Admin page lists every destination and place missing photos or sourced history, linked to
its editor. A gap with no freely licensed source anywhere can be marked “no free source” so the list shows only what
can still be filled. Public pages leave out sections that have no content instead of showing them empty; a place without
photos shows a “See photos on Google Maps” tile instead, which opens the place on Google Maps in a new tab.

**Import content:** Admin → *Import content* applies a content pack (JSON, kept in `content/`). It creates the
destinations and places it names that don't exist yet (with hero photo, photos and nearby places) and updates
existing ones in the listed fields only (text fields, extra Commons photos, “no free source” marks). It previews
every change (before and after, photo licences looked up) and applies nothing until you click *Apply*, under your
own sign-in, so it is recorded in the edit history. Re-applying the same pack changes nothing.

**Districts:** every destination has a *District* (country → state → district → destinations); the home page and
the destination page use it to browse. A district can hold several destinations. Set it in the destination editor or
in a pack's destination `fields.district`; destinations without one show under "Other places".

**Moving a place** to another destination keeps its id (so its page link and saved trips still work), photos and
edit history. In the place editor pick another *Destination*; in a content pack give an existing place a different
`destinationId`. Places it leaves behind stop listing it as nearby (each such edit is in the history), and its own
nearby places are then chosen from the new destination. Trips that already include it keep it.

```json
{ "destinations": [ { "id": "…", "fields": { "name": "…", "country": "…", "state": "…", "tagline": "…",
      "summary": "…", "bestTime": "…", "historySourceUrl": "…" },
    "heroPhoto": { "sourceUrl": "https://commons.wikimedia.org/wiki/File:…", "caption": "…" } } ],
  "places": [ { "id": "…", "destinationId": "… (new places; or another one to move a place)",
      "fields": { "name": "…", "circuit": "…", "area": "…", "tags": ["…"], "overview": "…", "nearby": ["place-id"] },
      "addPhotos": [ { "sourceUrl": "https://commons.wikimedia.org/wiki/File:…", "caption": "…" } ],
      "markNoFreeSource": ["PHOTOS", "HISTORY"] } ] }
```

**Edit history:** every admin write records who, when, what kind of edit and each changed field before and after
(saves that change nothing are not recorded). It is shown on the Admin page and in each editor, is admin-only, and
expires after `ROAMPLAN_HISTORY_RETENTION_DAYS` (default 365; 0 = keep forever).

**Photos** are links to Wikimedia Commons, never uploads. The API looks each new link up on Commons and stores the
image, author and licence that Commons reports; files that are not freely licensed, not photos, or too small are
refused. Photo lookup needs `ROAMPLAN_COMMONS_API_URL`, `ROAMPLAN_COMMONS_USER_AGENT` and `ROAMPLAN_COMMONS_LICENCES`;
without them, existing photos can still be reordered and removed. **Find photos** suggests candidates (the Wikipedia
article's main image and other photos, then a Commons search by name) for an admin to pick from; nothing is added
without that choice. With `ROAMPLAN_WIKIPEDIA_API_URL` unset it uses Commons search only.

**Ownership (no accounts yet):** the browser generates a random id, stored in `localStorage` and sent as `X-Client-Id`. It owns the trips created in that browser. Anyone with a trip link can view it, but only the owner can change it. This is not authentication: it's a stand-in until user accounts are added.

## Catalogue content

Content is edited on the site's **Admin** pages and stored in Cassandra, the source of truth. Production runs with
`ROAMPLAN_SEED_MODE=off`. `backend/src/main/resources/seed/catalog.json` is only starter data for an empty local or
test database; it is generated, so do not edit it by hand:

```bash
node scripts/build-seed.mjs     # reads legacy-static/destinations-data.js, then queries Wikipedia & Wikimedia Commons
```

* Overview, *why it's famous*, best time and practical notes are the curated editorial text from `legacy-static/destinations-data.js` — edit them there.
* *History & background* is the History section (or lead) of the place's Wikipedia article, shown with a link and CC BY-SA attribution. Places without a dedicated article show no history rather than invented text.
* Photos are up to 4 freely licensed Wikimedia Commons images per place, each displayed with its author and licence. Search-sourced images are filtered to files whose names mention the place.
* Currently 24 of 36 places have photos (20 of them have 3–4) and 18 have sourced history. Places without free photos (mostly small private estates, adventure operators and very local spots) show a placeholder.

Restart the API after regenerating. In the default `sync` mode a changed file is applied to new places and to places still as the seed wrote them; places edited in the database (`updated_by` is not `seed`) keep their edits, and places removed from the file are not deleted. Use `ROAMPLAN_SEED_MODE=force` locally to reset everything to the file.

## Deploy (free tiers)

```
GitHub Pages (React app)  ──HTTPS──▶  Render (Docker: Spring Boot API)  ──▶  DataStax Astra DB (Cassandra)
```

**1. Database — DataStax Astra DB**
1. Create a free account at <https://astra.datastax.com> and a **Serverless** database; name the keyspace `roamplan`.
2. In the database's *Connect* tab, download the **Secure Connect Bundle** (`secure-connect-<db>.zip`).
3. Generate an **application token** with the *Database Administrator* role and download its JSON file. Keep both files outside the repository.

The API creates its tables on first start. Astra does not allow creating keyspaces over CQL, which is why step 1 names it.

**Run locally against Astra (IntelliJ).** Edit the `RoamPlanApplication` run configuration and add these **VM options**. They hold file paths only, never the token:

```
-Droamplan.astra.secure-bundle=/path/to/secure-connect-roamplan.zip
-Droamplan.astra.token-file=/path/to/generated-token.json
-Dserver.port=8082
```

The token file can be the JSON downloaded from Astra or a text file containing only the token. Without these options, the API uses the local Cassandra.

**2. API — Render**
1. Sign in at <https://render.com> with GitHub, then choose **New → Blueprint** and select this repository. `render.yaml` defines a free Docker web service, `roamplan-api`.
2. In the service's **Environment → Secret Files**, add two files. Secret Files accept text only, so the zip bundle goes in base64-encoded:
   - `astra-bundle.b64`: run `base64 -i /path/to/secure-connect-roamplan.zip | pbcopy` (macOS) and paste.
   - `astra-token.json`: run `pbcopy < /path/to/generated-token.json` and paste.

   Render stores them encrypted and mounts them at `/etc/secrets/`; `render.yaml` only points at those paths. The API decodes the base64 bundle at startup (a plain zip also works, e.g. locally).
3. Deploy, then check `https://<service>.onrender.com/actuator/health` returns `{"status":"UP"}`.
   `https://<service>.onrender.com/actuator/info` shows the commit and branch Render is running (from Render's
   `RENDER_GIT_COMMIT` / `RENDER_GIT_BRANCH`). Every merge to `dev` deploys once its GitHub checks pass.

Free Render services sleep after about 15 minutes idle; the first request after that takes about a minute while the API wakes.

**Keeping the API awake (free tier).** Render's free instance sleeps after about 15 minutes without requests. Two pings keep it warm:

- **UptimeRobot (primary):** a free HTTP(s) monitor on `https://<service>.onrender.com/actuator/health`, checked every 5 minutes. It also emails the account owner if the API goes down. It lives in the owner's UptimeRobot account (dashboard.uptimerobot.com), not in this repo. If the API URL ever changes, edit that monitor, and use "Test Notification" to confirm alerts still arrive.
- **GitHub Actions (backup):** `.github/workflows/keep-awake.yml` pings the same endpoint every 5 minutes using the `API_BASE_URL` repository variable. GitHub may delay or skip scheduled runs, which is why it is only the backup. It can also be run by hand from the Actions tab. If the repository is made private, remove this workflow (it would use up the free monthly Actions minutes) and rely on UptimeRobot.

**3. Web app — GitHub Pages**
1. In the repository, go to **Settings → Pages** and set *Source* to **GitHub Actions** (this is already done).
2. In **Settings → Secrets and variables → Actions → Variables**, add `API_BASE_URL` = `https://<service>.onrender.com`.
3. Re-run *Deploy RoamPlan to GitHub Pages*, or push to `dev`.

With `API_BASE_URL` set, the workflow publishes the React app at <https://yashaswipratick.github.io/Itenary-planer/> and keeps the old site at `/legacy/`. Without it, the workflow keeps publishing the legacy site. If you host the web app elsewhere, add its origin to `ROAMPLAN_CORS_ORIGINS` on Render (comma-separated).

To test the production container locally: `docker build -t roamplan-api backend && docker run -p 8081:8080 -e CASSANDRA_CONTACT_POINTS=host.docker.internal:9042 roamplan-api`.

## Roadmap

- User accounts in place of the anonymous client id.
- An admin screen to add destinations, places and photos without regenerating the seed.
- More destinations.

## License

MIT. See [LICENSE](LICENSE). Photos and Wikipedia excerpts keep their own licences, credited in the app.

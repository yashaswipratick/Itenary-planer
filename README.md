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

Run the backend unit tests with `cd backend && ./mvnw test`; type-check and build the frontend with `cd frontend && npm run build`.

### Configuration (environment variables)

| Variable | Default | Purpose |
| --- | --- | --- |
| `CASSANDRA_CONTACT_POINTS` | `127.0.0.1:9042` | Cassandra host(s) |
| `CASSANDRA_DC` | `datacenter1` | Local datacenter name |
| `CASSANDRA_KEYSPACE` | `roamplan` | Keyspace (auto-created) |
| `SPRING_CASSANDRA_USERNAME` / `SPRING_CASSANDRA_PASSWORD` | — | Credentials for a secured cluster |
| `ROAMPLAN_SEED_MODE` | `upsert` | `upsert` (load seed every start), `if-empty`, or `off` |
| `ROAMPLAN_CORS_ORIGINS` | `http://localhost:5173` | Allowed browser origins when the web app is on another host |
| `PORT` | `8080` | API port |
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

**Ownership (no accounts yet):** the browser generates a random id, stored in `localStorage` and sent as `X-Client-Id`. It owns the trips created in that browser. Anyone with a trip link can view it, but only the owner can change it. This is not authentication: it's a stand-in until user accounts are added.

## Catalogue content

`backend/src/main/resources/seed/catalog.json` is generated — do not edit it by hand:

```bash
node scripts/build-seed.mjs     # reads legacy-static/destinations-data.js, then queries Wikipedia & Wikimedia Commons
```

* Overview, *why it's famous*, best time and practical notes are the curated editorial text from `legacy-static/destinations-data.js` — edit them there.
* *History & background* is the History section (or lead) of the place's Wikipedia article, shown with a link and CC BY-SA attribution. Places without a dedicated article show no history rather than invented text.
* Photos are up to 4 freely licensed Wikimedia Commons images per place, each displayed with its author and licence. Search-sourced images are filtered to files whose names mention the place.
* Currently 24 of 36 places have photos (20 of them have 3–4) and 18 have sourced history. Places without free photos (mostly small private estates, adventure operators and very local spots) show a placeholder.

Restart the API after regenerating; in the default `upsert` mode it reloads the seed.

## Roadmap

- Deploy: the API as a container (e.g. Render / Fly.io / Railway free tiers) with a hosted Cassandra-compatible database (DataStax Astra DB free tier), and the frontend on GitHub Pages / Netlify / Vercel with `VITE_API_BASE` set.
- User accounts in place of the anonymous client id.
- An admin screen to add destinations, places and photos without regenerating the seed.
- More destinations.

## License

MIT. See [LICENSE](LICENSE). Photos and Wikipedia excerpts keep their own licences, credited in the app.

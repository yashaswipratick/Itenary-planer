-- RoamPlan schema. Every statement is idempotent; it is applied at application start-up.
-- Statements are separated by semicolons at line ends. Tables are modelled per query (Cassandra style).

CREATE TYPE IF NOT EXISTS photo (
    url        text,
    caption    text,
    credit     text,
    license    text,
    source_url text
);

-- Q: list destinations / get one destination
CREATE TABLE IF NOT EXISTS destinations (
    id                 text PRIMARY KEY,
    name               text,
    country            text,
    state              text,
    tagline            text,
    summary            text,
    best_time          text,
    history_source_url text,
    hero_photo         frozen<photo>
);

-- Q: get full details of one place (detail page, itinerary planning)
CREATE TABLE IF NOT EXISTS places (
    id                 text PRIMARY KEY,
    destination_id     text,
    name               text,
    area               text,
    circuit            text,
    tags               list<text>,
    crowd              text,
    duration           text,
    overview           text,
    why_famous         text,
    best_time          text,
    history            text,
    history_source_url text,
    notes              text,
    map_query          text,
    official_url       text,
    nearby             list<text>,
    photos             list<frozen<photo>>
);

-- Q: list the places of a destination, grouped by circuit (browse page) - one partition per destination
CREATE TABLE IF NOT EXISTS places_by_destination (
    destination_id text,
    circuit        text,
    name           text,
    id             text,
    area           text,
    tags           list<text>,
    crowd          text,
    duration       text,
    overview       text,
    best_time      text,
    photo_count    int,
    cover_photo    frozen<photo>,
    PRIMARY KEY ((destination_id), circuit, name, id)
) WITH CLUSTERING ORDER BY (circuit ASC, name ASC, id ASC);

CREATE TYPE IF NOT EXISTS itinerary_stop (
    place_id         text,
    name             text,
    start_time       text,
    duration_minutes int,
    notes            text,
    map_query        text,
    visited          boolean
);

CREATE TYPE IF NOT EXISTS itinerary_day (
    day_number int,
    title      text,
    stops      list<frozen<itinerary_stop>>
);

-- Q: get / update / delete one itinerary (also used for share links)
CREATE TABLE IF NOT EXISTS itineraries (
    id             uuid PRIMARY KEY,
    owner_id       text,
    destination_id text,
    title          text,
    start_date     date,
    travellers     int,
    notes          text,
    days           list<frozen<itinerary_day>>,
    created_at     timestamp,
    updated_at     timestamp
);

-- Q: list the itineraries of one (anonymous, browser-generated) owner
CREATE TABLE IF NOT EXISTS itineraries_by_owner (
    owner_id       text,
    id             uuid,
    title          text,
    destination_id text,
    start_date     date,
    day_count      int,
    stop_count     int,
    updated_at     timestamp,
    PRIMARY KEY ((owner_id), id)
);

-- ---------------------------------------------------------------------------------------------
-- Migrations. "ALTER TABLE <t> ADD <column> <type>" is applied only when the column is missing,
-- so these are safe on every start and on databases created before the column existed.
-- ---------------------------------------------------------------------------------------------

-- Who last changed a row and when: "seed" for catalogue imports, an admin's email for edits.
-- Lets the seeder update seeded rows while never overwriting edited ones (issue #4).
ALTER TABLE destinations ADD updated_at timestamp;
ALTER TABLE destinations ADD updated_by text;
ALTER TABLE places ADD updated_at timestamp;
ALTER TABLE places ADD updated_by text;

-- District inside the state (country > state > district > destinations), shown in the browse view.
ALTER TABLE destinations ADD district text;

-- Q: which version of seed/catalog.json was last applied
CREATE TABLE IF NOT EXISTS seed_state (
    name       text PRIMARY KEY,
    version    text,
    applied_at timestamp
);

-- Hidden places are kept but not shown publicly (issue #8). Null = visible (seeded rows).
ALTER TABLE places ADD hidden boolean;
ALTER TABLE places_by_destination ADD hidden boolean;

-- Edit history of the catalogue (issue #10). Rows expire after roamplan.history.retention-days.
-- Q: recent changes across the catalogue, newest first; one partition per month (yyyy-MM, UTC) keeps partitions small
CREATE TABLE IF NOT EXISTS catalog_changes (
    month          text,
    id             timeuuid,
    changed_at     timestamp,
    entity_type    text,
    entity_id      text,
    entity_name    text,
    destination_id text,
    action         text,
    editor         text,
    fields         list<text>,
    before         map<text, text>,
    after          map<text, text>,
    PRIMARY KEY ((month), id)
) WITH CLUSTERING ORDER BY (id DESC);

-- Q: the history of one destination or place, newest first
CREATE TABLE IF NOT EXISTS catalog_changes_by_entity (
    entity_type    text,
    entity_id      text,
    id             timeuuid,
    changed_at     timestamp,
    entity_name    text,
    destination_id text,
    action         text,
    editor         text,
    fields         list<text>,
    before         map<text, text>,
    after          map<text, text>,
    PRIMARY KEY ((entity_type, entity_id), id)
) WITH CLUSTERING ORDER BY (id DESC);

-- Content gaps an admin has marked as "no free source" (issue #11), so the gaps list stops listing them.
-- Q: all marks (the catalogue is small; one partition per entity type)
CREATE TABLE IF NOT EXISTS accepted_gaps (
    entity_type text,
    entity_id   text,
    gap         text,
    accepted_at timestamp,
    accepted_by text,
    PRIMARY KEY ((entity_type), entity_id, gap)
);

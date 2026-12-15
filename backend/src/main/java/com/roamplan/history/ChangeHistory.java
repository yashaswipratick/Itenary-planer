package com.roamplan.history;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.BoundStatement;
import com.datastax.oss.driver.api.core.cql.PreparedStatement;
import com.datastax.oss.driver.api.core.cql.Row;
import com.datastax.oss.driver.api.core.uuid.Uuids;
import com.roamplan.history.Changes.FieldChange;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/** The catalogue's edit history: who changed what and when. Admin-only (it holds editors' emails). */
@Component
@EnableConfigurationProperties(HistoryProperties.class)
public class ChangeHistory {

    public static final String DESTINATION = "destination";
    public static final String PLACE = "place";

    /** What kind of edit it was. */
    public enum Action { CREATED, EDITED, HIDDEN, SHOWN, PHOTOS, HERO_PHOTO, GAPS, MOVED }

    public record Change(UUID id, Instant at, String entityType, String entityId, String entityName,
                         String destinationId, Action action, String editor, List<FieldChange> changes) {
    }

    private static final Logger log = LoggerFactory.getLogger(ChangeHistory.class);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final String COLUMNS = "id, changed_at, entity_type, entity_id, entity_name, destination_id, "
            + "action, editor, fields, before, after";

    private final CqlSession session;
    private final HistoryProperties props;
    private final Clock clock;
    private final PreparedStatement insertRecent;
    private final PreparedStatement insertByEntity;
    private final PreparedStatement selectRecent;
    private final PreparedStatement selectByEntity;

    @Autowired
    public ChangeHistory(CqlSession session, HistoryProperties props) {
        this(session, props, Clock.systemUTC());
    }

    ChangeHistory(CqlSession session, HistoryProperties props, Clock clock) {
        this.session = session;
        this.props = props;
        this.clock = clock;
        // the schema (schema.cql) is applied before this keyspace-bound session exists
        insertRecent = session.prepare("INSERT INTO catalog_changes (month, " + COLUMNS
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) USING TTL ?");
        insertByEntity = session.prepare("INSERT INTO catalog_changes_by_entity (" + COLUMNS
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) USING TTL ?");
        selectRecent = session.prepare("SELECT " + COLUMNS + " FROM catalog_changes WHERE month = ? LIMIT ?");
        selectByEntity = session.prepare("SELECT " + COLUMNS
                + " FROM catalog_changes_by_entity WHERE entity_type = ? AND entity_id = ? LIMIT ?");
    }

    /**
     * Records an edit, if it changed anything. The edit is already saved, so a failure here is logged rather than
     * undoing it.
     */
    public void record(String entityType, String entityId, String entityName, String destinationId, Action action,
                       String editor, Instant at, Map<String, String> before, Map<String, String> after) {
        List<FieldChange> changes = Changes.diff(before, after);
        if (changes.isEmpty()) {
            return;
        }
        List<String> fields = changes.stream().map(FieldChange::field).toList();
        Map<String, String> was = new LinkedHashMap<>();
        Map<String, String> now = new LinkedHashMap<>();
        for (FieldChange c : changes) {
            if (c.before() != null) {
                was.put(c.field(), c.before());
            }
            if (c.after() != null) {
                now.put(c.field(), c.after());
            }
        }
        UUID id = Uuids.timeBased();
        int ttl = props.ttlSeconds();
        String month = YearMonth.from(at.atZone(ZoneOffset.UTC)).format(MONTH);
        try {
            session.execute(insertRecent.bind(month, id, at, entityType, entityId, entityName, destinationId,
                    action.name(), editor, fields, was, now, ttl));
            session.execute(insertByEntity.bind(id, at, entityType, entityId, entityName, destinationId,
                    action.name(), editor, fields, was, now, ttl));
        } catch (RuntimeException e) {
            log.error("Could not record {} of {} {} by {}: {}", action, entityType, entityId, editor, e.toString());
        }
    }

    /** The newest changes across the catalogue. */
    public List<Change> recent(int limit) {
        List<Change> out = new ArrayList<>();
        YearMonth month = YearMonth.from(clock.instant().atZone(ZoneOffset.UTC));
        for (int i = 0; i < props.monthsToScan() && out.size() < limit; i++, month = month.minusMonths(1)) {
            BoundStatement q = selectRecent.bind(month.format(MONTH), limit - out.size());
            session.execute(q).forEach(row -> out.add(change(row)));
        }
        return out;
    }

    /** The newest changes of one destination or place. */
    public List<Change> of(String entityType, String entityId, int limit) {
        List<Change> out = new ArrayList<>();
        session.execute(selectByEntity.bind(entityType, entityId, limit)).forEach(row -> out.add(change(row)));
        return out;
    }

    private static Change change(Row row) {
        List<String> fields = row.getList("fields", String.class);
        Map<String, String> was = row.getMap("before", String.class, String.class);
        Map<String, String> now = row.getMap("after", String.class, String.class);
        List<FieldChange> changes = fields.stream().map(f -> new FieldChange(f, was.get(f), now.get(f))).toList();
        Action action;
        try {
            action = Action.valueOf(row.getString("action"));
        } catch (IllegalArgumentException | NullPointerException e) {
            action = Action.EDITED;
        }
        return new Change(row.getUuid("id"), row.getInstant("changed_at"), row.getString("entity_type"),
                row.getString("entity_id"), row.getString("entity_name"), row.getString("destination_id"), action,
                row.getString("editor"), changes);
    }
}

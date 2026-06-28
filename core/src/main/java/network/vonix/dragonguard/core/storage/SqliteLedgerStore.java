package network.vonix.dragonguard.core.storage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * SQLite-backed implementation of {@link LedgerStore}.
 *
 * <p>Schema matches SHARED-CONTRACTS.md §3 verbatim (see {@link Migrations}).
 * All JDBC work is contained inside try-with-resources.
 */
public final class SqliteLedgerStore implements LedgerStore {

    private static final Logger LOG = LoggerFactory.getLogger("network.vonix.dragonguard");

    private final ConnectionFactory connections;
    private final ObjectMapper mapper;
    private final EventCodec eventCodec;

    public SqliteLedgerStore(Path dbFile) {
        try {
            Files.createDirectories(dbFile.toAbsolutePath().getParent());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create DB parent dir for " + dbFile, e);
        }
        this.connections = new ConnectionFactory(dbFile);
        this.mapper = new ObjectMapper().configure(SerializationFeature.INDENT_OUTPUT, false);
        this.eventCodec = new EventCodec(mapper);

        try (Connection c = connections.get()) {
            int existing = Migrations.currentUserVersion(c);
            if (existing != 0 && existing != Migrations.SCHEMA_VERSION) {
                throw new IllegalStateException(
                        "Refusing to open DB with schema version " + existing
                                + " (expected " + Migrations.SCHEMA_VERSION + ")");
            }
            Migrations.apply(c);
        } catch (SQLException e) {
            throw new CorruptLedgerException("Failed to initialise ledger DB at " + dbFile, e);
        }
        LOG.info("DragonGuard ledger ready at {}", dbFile);
    }

    // ----- writes ---------------------------------------------------------

    private static final String UPSERT_SQL = """
            INSERT INTO dragons(
                entity_uuid, entity_type_key, display_name, owner_uuid, owner_name,
                dimension_key, pos_x, pos_y, pos_z, chunk_x, chunk_z,
                health, max_health, nbt_blob, snapshot_epoch_ms,
                status, first_seen_epoch_ms, updated_epoch_ms
            ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(entity_uuid) DO UPDATE SET
                entity_type_key   = excluded.entity_type_key,
                display_name      = excluded.display_name,
                owner_uuid        = excluded.owner_uuid,
                owner_name        = excluded.owner_name,
                dimension_key     = excluded.dimension_key,
                pos_x             = excluded.pos_x,
                pos_y             = excluded.pos_y,
                pos_z             = excluded.pos_z,
                chunk_x           = excluded.chunk_x,
                chunk_z           = excluded.chunk_z,
                health            = excluded.health,
                max_health        = excluded.max_health,
                nbt_blob          = excluded.nbt_blob,
                snapshot_epoch_ms = excluded.snapshot_epoch_ms,
                updated_epoch_ms  = excluded.updated_epoch_ms
            """;

    @Override
    public void upsert(DragonAdapter.DragonSnapshot s) {
        long now = System.currentTimeMillis();
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(UPSERT_SQL)) {
            ps.setString(1, s.entityUuid().toString());
            ps.setString(2, s.entityTypeKey());
            ps.setString(3, s.displayName());
            ps.setString(4, s.ownerUuid().map(UUID::toString).orElse(null));
            ps.setString(5, s.ownerName().orElse(null));
            ps.setString(6, s.dimensionKey());
            ps.setDouble(7, s.posX());
            ps.setDouble(8, s.posY());
            ps.setDouble(9, s.posZ());
            ps.setLong(10, s.chunkX());
            ps.setLong(11, s.chunkZ());
            ps.setDouble(12, s.health());
            ps.setDouble(13, s.maxHealth());
            ps.setBytes(14, s.nbtBlob() == null ? new byte[0] : s.nbtBlob());
            ps.setLong(15, s.snapshotEpochMs());
            ps.setString(16, Status.LIVE.name());
            ps.setLong(17, now);
            ps.setLong(18, now);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new CorruptLedgerException("upsert failed for " + s.entityUuid(), e);
        }
    }

    @Override
    public void setStatus(UUID entityUuid, Status status) {
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE dragons SET status = ?, updated_epoch_ms = ? WHERE entity_uuid = ?")) {
            ps.setString(1, status.name());
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, entityUuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new CorruptLedgerException("setStatus failed", e);
        }
    }

    @Override
    public void forget(UUID entityUuid) {
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement("DELETE FROM dragons WHERE entity_uuid = ?")) {
            ps.setString(1, entityUuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new CorruptLedgerException("forget failed", e);
        }
    }

    // ----- reads ----------------------------------------------------------

    private static final String SELECT_COLS =
            "entity_uuid, entity_type_key, display_name, owner_uuid, owner_name, " +
            "dimension_key, pos_x, pos_y, pos_z, chunk_x, chunk_z, health, max_health, " +
            "nbt_blob, snapshot_epoch_ms, status, first_seen_epoch_ms, updated_epoch_ms";

    @Override
    public Optional<DragonAdapter.DragonSnapshot> latest(UUID entityUuid) {
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT " + SELECT_COLS + " FROM dragons WHERE entity_uuid = ?")) {
            ps.setString(1, entityUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(readSnapshot(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new CorruptLedgerException("latest failed", e);
        }
    }

    @Override
    public List<DragonAdapter.DragonSnapshot> byOwner(UUID ownerUuid) {
        return queryList(
                "SELECT " + SELECT_COLS + " FROM dragons WHERE owner_uuid = ? ORDER BY updated_epoch_ms DESC",
                ps -> ps.setString(1, ownerUuid.toString()));
    }

    @Override
    public List<DragonAdapter.DragonSnapshot> lost() {
        return queryList(
                "SELECT " + SELECT_COLS + " FROM dragons WHERE status = 'LOST' ORDER BY updated_epoch_ms DESC",
                ps -> {});
    }

    private interface PSBinder { void bind(PreparedStatement ps) throws SQLException; }

    private List<DragonAdapter.DragonSnapshot> queryList(String sql, PSBinder binder) {
        List<DragonAdapter.DragonSnapshot> out = new ArrayList<>();
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(readSnapshot(rs));
            }
        } catch (SQLException e) {
            throw new CorruptLedgerException("query failed: " + sql, e);
        }
        return out;
    }

    private static DragonAdapter.DragonSnapshot readSnapshot(ResultSet rs) throws SQLException {
        String ownerUuid = rs.getString("owner_uuid");
        String ownerName = rs.getString("owner_name");
        byte[] blob = rs.getBytes("nbt_blob");
        return new DragonAdapter.DragonSnapshot(
                UUID.fromString(rs.getString("entity_uuid")),
                rs.getString("entity_type_key"),
                rs.getString("display_name"),
                ownerUuid == null ? Optional.empty() : Optional.of(UUID.fromString(ownerUuid)),
                ownerName == null ? Optional.empty() : Optional.of(ownerName),
                rs.getString("dimension_key"),
                rs.getDouble("pos_x"), rs.getDouble("pos_y"), rs.getDouble("pos_z"),
                rs.getLong("chunk_x"), rs.getLong("chunk_z"),
                rs.getFloat("health"), rs.getFloat("max_health"),
                blob == null ? new byte[0] : blob,
                rs.getLong("snapshot_epoch_ms"));
    }

    // ----- events ---------------------------------------------------------

    @Override
    public void appendEvent(DragonEvent event) {
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO dragon_events(entity_uuid, epoch_ms, event_kind, payload_json) VALUES (?,?,?,?)")) {
            ps.setString(1, event.entityUuid().toString());
            ps.setLong(2, event.epochMs());
            ps.setString(3, eventCodec.kindOf(event));
            ps.setString(4, eventCodec.encodePayload(event));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new CorruptLedgerException("appendEvent failed", e);
        }
    }

    @Override
    public List<DragonEvent> recentEvents(UUID entityUuid, int limit) {
        List<DragonEvent> out = new ArrayList<>();
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT event_kind, epoch_ms, payload_json FROM dragon_events " +
                     "WHERE entity_uuid = ? ORDER BY id DESC LIMIT ?")) {
            ps.setString(1, entityUuid.toString());
            ps.setInt(2, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(eventCodec.decode(
                            rs.getString("event_kind"),
                            entityUuid,
                            rs.getLong("epoch_ms"),
                            rs.getString("payload_json")));
                }
            }
        } catch (SQLException e) {
            throw new CorruptLedgerException("recentEvents failed", e);
        }
        return out;
    }

    // ----- stats ----------------------------------------------------------

    @Override
    public Stats stats() {
        long tracked = 0, lost = 0, restoredLifetime = 0, orphan = 0;
        Map<String, Long> bySpecies = new LinkedHashMap<>();
        try (Connection c = connections.get();
             Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) AS n FROM dragons WHERE status != 'FORGOTTEN'")) {
                if (rs.next()) tracked = rs.getLong("n");
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) AS n FROM dragons WHERE status = 'LOST'")) {
                if (rs.next()) lost = rs.getLong("n");
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) AS n FROM dragon_events WHERE event_kind = 'RESTORED'")) {
                if (rs.next()) restoredLifetime = rs.getLong("n");
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) AS n FROM dragons WHERE owner_uuid IS NULL")) {
                if (rs.next()) orphan = rs.getLong("n");
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT entity_type_key, COUNT(*) AS n FROM dragons GROUP BY entity_type_key")) {
                while (rs.next()) bySpecies.put(rs.getString(1), rs.getLong(2));
            }
        } catch (SQLException e) {
            throw new CorruptLedgerException("stats failed", e);
        }
        return new Stats(tracked, lost, restoredLifetime, orphan, bySpecies);
    }

    // ----- export / import ------------------------------------------------

    @Override
    public void exportJson(Path path) throws IOException {
        ObjectNode root = mapper.createObjectNode();
        root.put("version", 1);
        root.put("exportedAt", System.currentTimeMillis());

        ArrayNode dragons = root.putArray("dragons");
        ArrayNode events = root.putArray("events");

        try (Connection c = connections.get();
             Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT " + SELECT_COLS + " FROM dragons ORDER BY entity_uuid")) {
                while (rs.next()) dragons.add(rowToDragonNode(rs));
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT entity_uuid, epoch_ms, event_kind, payload_json FROM dragon_events ORDER BY id")) {
                while (rs.next()) {
                    ObjectNode n = mapper.createObjectNode();
                    n.put("kind", rs.getString("event_kind"));
                    n.put("entityUuid", rs.getString("entity_uuid"));
                    n.put("epochMs", rs.getLong("epoch_ms"));
                    n.put("payloadJson", rs.getString("payload_json"));
                    events.add(n);
                }
            }
        } catch (SQLException e) {
            throw new IOException("exportJson failed", e);
        }
        Files.createDirectories(path.toAbsolutePath().getParent());
        mapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), root);
    }

    private ObjectNode rowToDragonNode(ResultSet rs) throws SQLException {
        ObjectNode n = mapper.createObjectNode();
        n.put("entityUuid", rs.getString("entity_uuid"));
        n.put("entityTypeKey", rs.getString("entity_type_key"));
        n.put("displayName", rs.getString("display_name"));
        n.put("ownerUuid", rs.getString("owner_uuid"));
        n.put("ownerName", rs.getString("owner_name"));
        n.put("dimensionKey", rs.getString("dimension_key"));
        n.put("posX", rs.getDouble("pos_x"));
        n.put("posY", rs.getDouble("pos_y"));
        n.put("posZ", rs.getDouble("pos_z"));
        n.put("chunkX", rs.getLong("chunk_x"));
        n.put("chunkZ", rs.getLong("chunk_z"));
        n.put("health", rs.getFloat("health"));
        n.put("maxHealth", rs.getFloat("max_health"));
        byte[] blob = rs.getBytes("nbt_blob");
        n.put("nbtBlob", NbtBlobCodec.encode(blob));
        n.put("snapshotEpochMs", rs.getLong("snapshot_epoch_ms"));
        n.put("status", rs.getString("status"));
        n.put("firstSeenEpochMs", rs.getLong("first_seen_epoch_ms"));
        n.put("updatedEpochMs", rs.getLong("updated_epoch_ms"));
        return n;
    }

    @Override
    public void importJson(Path path, boolean replace) throws IOException {
        JsonNode root = mapper.readTree(path.toFile());
        if (!root.isObject() || root.path("version").asInt() != 1) {
            throw new IOException("Unsupported export format at " + path);
        }
        try (Connection c = connections.get()) {
            c.setAutoCommit(false);
            try {
                if (replace) {
                    try (Statement st = c.createStatement()) {
                        st.execute("DELETE FROM dragons");
                        st.execute("DELETE FROM dragon_events");
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("""
                        INSERT OR REPLACE INTO dragons(
                            entity_uuid, entity_type_key, display_name, owner_uuid, owner_name,
                            dimension_key, pos_x, pos_y, pos_z, chunk_x, chunk_z,
                            health, max_health, nbt_blob, snapshot_epoch_ms,
                            status, first_seen_epoch_ms, updated_epoch_ms
                        ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                        """)) {
                    for (JsonNode d : root.path("dragons")) {
                        bindDragonInsert(ps, d);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO dragon_events(entity_uuid, epoch_ms, event_kind, payload_json) VALUES (?,?,?,?)")) {
                    for (JsonNode e : root.path("events")) {
                        ps.setString(1, e.path("entityUuid").asText());
                        ps.setLong(2, e.path("epochMs").asLong());
                        ps.setString(3, e.path("kind").asText());
                        ps.setString(4, e.path("payloadJson").asText());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw new IOException("importJson failed", e);
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IOException("importJson connection error", e);
        }
    }

    private static void bindDragonInsert(PreparedStatement ps, JsonNode d) throws SQLException {
        ps.setString(1, d.path("entityUuid").asText());
        ps.setString(2, d.path("entityTypeKey").asText());
        ps.setString(3, asNullable(d, "displayName"));
        ps.setString(4, asNullable(d, "ownerUuid"));
        ps.setString(5, asNullable(d, "ownerName"));
        ps.setString(6, d.path("dimensionKey").asText());
        ps.setDouble(7, d.path("posX").asDouble());
        ps.setDouble(8, d.path("posY").asDouble());
        ps.setDouble(9, d.path("posZ").asDouble());
        ps.setLong(10, d.path("chunkX").asLong());
        ps.setLong(11, d.path("chunkZ").asLong());
        ps.setDouble(12, d.path("health").asDouble());
        ps.setDouble(13, d.path("maxHealth").asDouble());
        ps.setBytes(14, NbtBlobCodec.decode(d.path("nbtBlob").asText("")));
        ps.setLong(15, d.path("snapshotEpochMs").asLong());
        ps.setString(16, d.path("status").asText("LIVE"));
        ps.setLong(17, d.path("firstSeenEpochMs").asLong());
        ps.setLong(18, d.path("updatedEpochMs").asLong());
    }

    private static String asNullable(JsonNode n, String f) {
        JsonNode v = n.get(f);
        return (v == null || v.isNull()) ? null : v.asText();
    }

    // ----- lifecycle ------------------------------------------------------

    @Override
    public void close() {
        connections.close();
    }
}

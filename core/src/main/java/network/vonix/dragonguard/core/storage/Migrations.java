package network.vonix.dragonguard.core.storage;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Schema migrations for the SQLite ledger. The DDL here is quoted verbatim from
 * SHARED-CONTRACTS.md section 3 and the schema version is pinned via
 * {@code PRAGMA user_version = 1}.
 */
final class Migrations {

    static final int SCHEMA_VERSION = 1;

    // === BEGIN VERBATIM DDL (SHARED-CONTRACTS.md §3) ===
    private static final String DDL_DRAGONS = """
            CREATE TABLE IF NOT EXISTS dragons (
                entity_uuid       TEXT PRIMARY KEY,
                entity_type_key   TEXT NOT NULL,
                display_name      TEXT,
                owner_uuid        TEXT,
                owner_name        TEXT,
                dimension_key     TEXT NOT NULL,
                pos_x             REAL NOT NULL,
                pos_y             REAL NOT NULL,
                pos_z             REAL NOT NULL,
                chunk_x           INTEGER NOT NULL,
                chunk_z           INTEGER NOT NULL,
                health            REAL NOT NULL,
                max_health        REAL NOT NULL,
                nbt_blob          BLOB NOT NULL,
                snapshot_epoch_ms INTEGER NOT NULL,
                status            TEXT NOT NULL DEFAULT 'LIVE',
                first_seen_epoch_ms INTEGER NOT NULL,
                updated_epoch_ms  INTEGER NOT NULL
            )
            """;

    private static final String[] OTHER_DDL = {
            "CREATE INDEX IF NOT EXISTS idx_dragons_owner    ON dragons(owner_uuid)",
            "CREATE INDEX IF NOT EXISTS idx_dragons_status   ON dragons(status)",
            "CREATE INDEX IF NOT EXISTS idx_dragons_species  ON dragons(entity_type_key)",
            """
            CREATE TABLE IF NOT EXISTS dragon_events (
                id                INTEGER PRIMARY KEY AUTOINCREMENT,
                entity_uuid       TEXT NOT NULL,
                epoch_ms          INTEGER NOT NULL,
                event_kind        TEXT NOT NULL,
                payload_json      TEXT NOT NULL
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_events_entity ON dragon_events(entity_uuid)",
            "CREATE INDEX IF NOT EXISTS idx_events_kind   ON dragon_events(event_kind)",
            """
            CREATE TABLE IF NOT EXISTS dragon_aliases (
                entity_uuid       TEXT NOT NULL,
                alias             TEXT NOT NULL,
                PRIMARY KEY (entity_uuid, alias)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS pending_transfers (
                transfer_id       TEXT PRIMARY KEY,
                entity_uuid       TEXT NOT NULL,
                from_owner        TEXT NOT NULL,
                to_owner          TEXT NOT NULL,
                expires_epoch_ms  INTEGER NOT NULL
            )
            """
    };
    // === END VERBATIM DDL ===

    private Migrations() {}

    static void apply(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute(DDL_DRAGONS);
            for (String ddl : OTHER_DDL) {
                st.execute(ddl);
            }
            st.execute("PRAGMA user_version = " + SCHEMA_VERSION);
        }
    }

    static int currentUserVersion(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : -1;
        }
    }
}

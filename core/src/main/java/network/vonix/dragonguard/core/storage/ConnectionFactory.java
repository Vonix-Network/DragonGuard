package network.vonix.dragonguard.core.storage;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Hands out JDBC connections, transparently using HikariCP if it happens to be
 * on the classpath. Falls back to {@link DriverManager} otherwise (the
 * declared dependency set for the core module does not pull in Hikari).
 */
final class ConnectionFactory implements AutoCloseable {

    private final String jdbcUrl;
    private final Object hikariDataSource; // null when running on DriverManager
    private final Method hikariGetConnection;
    private final Method hikariClose;

    ConnectionFactory(Path dbFile) {
        this.jdbcUrl = "jdbc:sqlite:" + dbFile.toAbsolutePath();
        Object ds = null;
        Method getConn = null;
        Method close = null;
        try {
            Class<?> cfg = Class.forName("com.zaxxer.hikari.HikariConfig");
            Class<?> dsCls = Class.forName("com.zaxxer.hikari.HikariDataSource");
            Object hcfg = cfg.getDeclaredConstructor().newInstance();
            cfg.getMethod("setJdbcUrl", String.class).invoke(hcfg, jdbcUrl);
            cfg.getMethod("setMaximumPoolSize", int.class).invoke(hcfg, 4);
            cfg.getMethod("setPoolName", String.class).invoke(hcfg, "dragonguard-sqlite");
            ds = dsCls.getConstructor(cfg).newInstance(hcfg);
            getConn = dsCls.getMethod("getConnection");
            close = dsCls.getMethod("close");
        } catch (ReflectiveOperationException | LinkageError e) {
            ds = null;
        }
        this.hikariDataSource = ds;
        this.hikariGetConnection = getConn;
        this.hikariClose = close;
        // Ensure SQLite driver is registered.
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("sqlite-jdbc driver not on classpath", e);
        }
    }

    Connection get() throws SQLException {
        if (hikariDataSource != null) {
            try {
                return (Connection) hikariGetConnection.invoke(hikariDataSource);
            } catch (ReflectiveOperationException e) {
                throw new SQLException("Hikari getConnection failed", e);
            }
        }
        Connection c = DriverManager.getConnection(jdbcUrl);
        c.setAutoCommit(true);
        return c;
    }

    String jdbcUrl() {
        return jdbcUrl;
    }

    @Override
    public void close() {
        if (hikariDataSource != null) {
            try {
                hikariClose.invoke(hikariDataSource);
            } catch (ReflectiveOperationException ignored) {
                // best-effort
            }
        }
    }
}

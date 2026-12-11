package me.rexsystems.rexInvRestore.storage;

import me.rexsystems.rexInvRestore.backup.Backup;
import me.rexsystems.rexInvRestore.backup.BackupCause;
import me.rexsystems.rexInvRestore.backup.BackupSummary;
import me.rexsystems.rexInvRestore.backup.NewBackup;
import me.rexsystems.rexInvRestore.backup.PendingRestore;
import me.rexsystems.rexInvRestore.backup.RestoreMode;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * JDBC access for SQLite and MySQL. Not thread safe: the backup service calls it from one thread.
 */
public final class BackupRepository {

    private static final String SUMMARY_COLUMNS = "id, player_uuid, player_name, created_at, cause, world, x, y, z, "
            + "xp_level, health, food, item_count, (ender_chest IS NOT NULL) AS has_ender, death_message, "
            + "restored_at, restored_by";

    private final StorageSettings settings;
    private final Logger logger;
    private final String backups;
    private final String pending;
    private Driver driver;
    private Connection connection;

    public BackupRepository(StorageSettings settings, Logger logger) {
        this.settings = settings;
        this.logger = logger;
        this.backups = settings.backupsTable();
        this.pending = settings.pendingTable();
    }

    public void open() throws SQLException {
        if (settings.dialect() == StorageSettings.Dialect.SQLITE) {
            File parent = settings.sqliteFile().getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new SQLException("Could not create " + parent.getAbsolutePath());
            }
        }
        this.driver = loadDriver();
        connection();
        createTables();
    }

    public long insert(NewBackup backup) throws SQLException {
        String sql = "INSERT INTO " + backups + " (player_uuid, player_name, created_at, cause, world, x, y, z, yaw, pitch, "
                + "xp_level, xp_progress, health, food, item_count, inventory, ender_chest, death_message, restored_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)";
        try (PreparedStatement statement = connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, backup.playerId().toString());
            statement.setString(2, backup.playerName());
            statement.setLong(3, backup.createdAt());
            statement.setString(4, backup.cause().name());
            statement.setString(5, backup.world());
            statement.setDouble(6, backup.x());
            statement.setDouble(7, backup.y());
            statement.setDouble(8, backup.z());
            statement.setFloat(9, backup.yaw());
            statement.setFloat(10, backup.pitch());
            statement.setInt(11, backup.level());
            statement.setFloat(12, backup.exp());
            statement.setDouble(13, backup.health());
            statement.setInt(14, backup.food());
            statement.setInt(15, backup.itemCount());
            statement.setBytes(16, backup.inventory());
            statement.setBytes(17, backup.enderChest());
            statement.setString(18, backup.deathMessage());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys != null && keys.next()) {
                    return keys.getLong(1);
                }
            } catch (SQLException ignored) {
                // Some drivers do not hand back keys. The id is only used in messages.
            }
            return -1L;
        }
    }

    public List<BackupSummary> list(UUID playerId, int limit) throws SQLException {
        String sql = "SELECT " + SUMMARY_COLUMNS + " FROM " + backups
                + " WHERE player_uuid = ? ORDER BY created_at DESC, id DESC LIMIT ?";
        List<BackupSummary> result = new ArrayList<>();
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, Math.max(1, limit));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    BackupSummary summary = readSummary(rows);
                    if (summary != null) {
                        result.add(summary);
                    }
                }
            }
        }
        return result;
    }

    public Optional<BackupSummary> latest(UUID playerId, BackupCause cause) throws SQLException {
        String sql = "SELECT " + SUMMARY_COLUMNS + " FROM " + backups
                + " WHERE player_uuid = ?" + (cause == null ? "" : " AND cause = ?")
                + " ORDER BY created_at DESC, id DESC LIMIT 1";
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            if (cause != null) {
                statement.setString(2, cause.name());
            }
            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    return Optional.ofNullable(readSummary(rows));
                }
            }
        }
        return Optional.empty();
    }

    public Optional<Backup> load(long id) throws SQLException, IOException {
        String sql = "SELECT " + SUMMARY_COLUMNS + ", yaw, pitch, xp_progress, inventory, ender_chest FROM " + backups
                + " WHERE id = ?";
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return Optional.empty();
                }
                BackupSummary summary = readSummary(rows);
                if (summary == null) {
                    return Optional.empty();
                }
                byte[] ender = rows.getBytes("ender_chest");
                return Optional.of(new Backup(
                        summary,
                        rows.getFloat("xp_progress"),
                        rows.getFloat("yaw"),
                        rows.getFloat("pitch"),
                        ItemCodec.decode(rows.getBytes("inventory")),
                        ender == null ? null : ItemCodec.decode(ender)));
            }
        }
    }

    public Optional<KnownPlayer> findByName(String name) throws SQLException {
        String sql = "SELECT player_uuid, player_name FROM " + backups
                + " WHERE LOWER(player_name) = LOWER(?) ORDER BY created_at DESC LIMIT 1";
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setString(1, name);
            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    UUID id = parseUuid(rows.getString("player_uuid"));
                    if (id != null) {
                        return Optional.of(new KnownPlayer(id, rows.getString("player_name")));
                    }
                }
            }
        }
        return Optional.empty();
    }

    public List<String> knownNames(String prefix, int limit) throws SQLException {
        String sql = "SELECT DISTINCT player_name FROM " + backups + " WHERE LOWER(player_name) LIKE ? LIMIT ?";
        List<String> names = new ArrayList<>();
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setString(1, prefix.toLowerCase(java.util.Locale.ROOT) + "%");
            statement.setInt(2, limit);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    names.add(rows.getString(1));
                }
            }
        }
        return names;
    }

    public void markRestored(long id, String by, long at) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement(
                "UPDATE " + backups + " SET restored_at = ?, restored_by = ? WHERE id = ?")) {
            statement.setLong(1, at);
            statement.setString(2, by);
            statement.setLong(3, id);
            statement.executeUpdate();
        }
    }

    public boolean delete(long id) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement("DELETE FROM " + backups + " WHERE id = ?")) {
            statement.setLong(1, id);
            return statement.executeUpdate() > 0;
        }
    }

    public int deleteAll(UUID playerId) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement(
                "DELETE FROM " + backups + " WHERE player_uuid = ?")) {
            statement.setString(1, playerId.toString());
            return statement.executeUpdate();
        }
    }

    /**
     * Keeps the newest {@code keep} backups of one cause for one player and deletes the rest.
     */
    public int trim(UUID playerId, BackupCause cause, int keep) throws SQLException {
        if (keep <= 0) {
            return 0;
        }
        List<Long> doomed = new ArrayList<>();
        try (PreparedStatement statement = connection().prepareStatement(
                "SELECT id FROM " + backups + " WHERE player_uuid = ? AND cause = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT 1000000 OFFSET ?")) {
            statement.setString(1, playerId.toString());
            statement.setString(2, cause.name());
            statement.setInt(3, keep);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    doomed.add(rows.getLong(1));
                }
            }
        }
        if (doomed.isEmpty()) {
            return 0;
        }
        int removed = 0;
        try (PreparedStatement statement = connection().prepareStatement("DELETE FROM " + backups + " WHERE id = ?")) {
            for (Long id : doomed) {
                statement.setLong(1, id);
                statement.addBatch();
            }
            for (int count : statement.executeBatch()) {
                removed += Math.max(0, count);
            }
        }
        return removed;
    }

    public int deleteOlderThan(long cutoff) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement(
                "DELETE FROM " + backups + " WHERE created_at < ?")) {
            statement.setLong(1, cutoff);
            return statement.executeUpdate();
        }
    }

    public void addPending(UUID playerId, long backupId, RestoreMode mode, String requestedBy, long at) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement(
                "INSERT INTO " + pending + " (player_uuid, backup_id, mode, requested_by, created_at) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, playerId.toString());
            statement.setLong(2, backupId);
            statement.setString(3, mode.name());
            statement.setString(4, requestedBy);
            statement.setLong(5, at);
            statement.executeUpdate();
        }
    }

    /**
     * Reads and removes every queued restore for a player, oldest first.
     */
    public List<PendingRestore> claimPending(UUID playerId) throws SQLException {
        List<PendingRestore> result = new ArrayList<>();
        try (PreparedStatement statement = connection().prepareStatement(
                "SELECT id, backup_id, mode, requested_by, created_at FROM " + pending
                        + " WHERE player_uuid = ? ORDER BY created_at ASC, id ASC")) {
            statement.setString(1, playerId.toString());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    RestoreMode mode;
                    try {
                        mode = RestoreMode.valueOf(rows.getString("mode"));
                    } catch (IllegalArgumentException ex) {
                        continue;
                    }
                    result.add(new PendingRestore(rows.getLong("id"), playerId, rows.getLong("backup_id"), mode,
                            rows.getString("requested_by"), rows.getLong("created_at")));
                }
            }
        }
        if (!result.isEmpty()) {
            try (PreparedStatement statement = connection().prepareStatement(
                    "DELETE FROM " + pending + " WHERE player_uuid = ?")) {
                statement.setString(1, playerId.toString());
                statement.executeUpdate();
            }
        }
        return result;
    }

    public void close() {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException ex) {
            logger.warning("Could not close the database: " + ex.getMessage());
        }
        connection = null;
    }

    private Connection connection() throws SQLException {
        if (connection != null) {
            boolean valid;
            try {
                valid = !connection.isClosed() && (settings.dialect() == StorageSettings.Dialect.SQLITE || connection.isValid(2));
            } catch (SQLException ex) {
                valid = false;
            }
            if (valid) {
                return connection;
            }
            close();
        }
        Properties properties = new Properties();
        String url;
        if (settings.dialect() == StorageSettings.Dialect.SQLITE) {
            url = "jdbc:sqlite:" + settings.sqliteFile().getAbsolutePath();
        } else {
            url = "jdbc:mysql://" + settings.host() + ":" + settings.port() + "/" + settings.database()
                    + "?useSSL=" + settings.useSsl()
                    + (settings.properties() == null || settings.properties().isBlank() ? "" : "&" + settings.properties());
            properties.setProperty("user", settings.username());
            properties.setProperty("password", settings.password());
        }
        Connection opened = driver.connect(url, properties);
        if (opened == null) {
            throw new SQLException("The JDBC driver refused " + settings.dialect().name().toLowerCase() + " connection");
        }
        if (settings.dialect() == StorageSettings.Dialect.SQLITE) {
            try (Statement statement = opened.createStatement()) {
                statement.execute("PRAGMA journal_mode=WAL");
                statement.execute("PRAGMA busy_timeout=5000");
                statement.execute("PRAGMA synchronous=NORMAL");
            }
        }
        connection = opened;
        return connection;
    }

    private void createTables() throws SQLException {
        try (Statement statement = connection().createStatement()) {
            if (settings.dialect() == StorageSettings.Dialect.SQLITE) {
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + backups + " ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "player_uuid VARCHAR(36) NOT NULL, player_name VARCHAR(16) NOT NULL, "
                        + "created_at BIGINT NOT NULL, cause VARCHAR(24) NOT NULL, world VARCHAR(128), "
                        + "x DOUBLE NOT NULL, y DOUBLE NOT NULL, z DOUBLE NOT NULL, yaw FLOAT NOT NULL, pitch FLOAT NOT NULL, "
                        + "xp_level INT NOT NULL, xp_progress FLOAT NOT NULL, health DOUBLE NOT NULL, food INT NOT NULL, "
                        + "item_count INT NOT NULL, inventory BLOB NOT NULL, ender_chest BLOB, death_message TEXT, "
                        + "restored_at BIGINT NOT NULL DEFAULT 0, restored_by VARCHAR(16))");
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS " + backups + "_player ON " + backups
                        + " (player_uuid, created_at)");
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS " + backups + "_name ON " + backups
                        + " (player_name)");
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + pending + " ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, player_uuid VARCHAR(36) NOT NULL, "
                        + "backup_id BIGINT NOT NULL, mode VARCHAR(16) NOT NULL, requested_by VARCHAR(16), "
                        + "created_at BIGINT NOT NULL)");
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS " + pending + "_player ON " + pending
                        + " (player_uuid)");
            } else {
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + backups + " ("
                        + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, "
                        + "player_uuid VARCHAR(36) NOT NULL, player_name VARCHAR(16) NOT NULL, "
                        + "created_at BIGINT NOT NULL, cause VARCHAR(24) NOT NULL, world VARCHAR(128), "
                        + "x DOUBLE NOT NULL, y DOUBLE NOT NULL, z DOUBLE NOT NULL, yaw FLOAT NOT NULL, pitch FLOAT NOT NULL, "
                        + "xp_level INT NOT NULL, xp_progress FLOAT NOT NULL, health DOUBLE NOT NULL, food INT NOT NULL, "
                        + "item_count INT NOT NULL, inventory MEDIUMBLOB NOT NULL, ender_chest MEDIUMBLOB, "
                        + "death_message TEXT, restored_at BIGINT NOT NULL DEFAULT 0, restored_by VARCHAR(16), "
                        + "INDEX idx_player (player_uuid, created_at), INDEX idx_name (player_name)"
                        + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + pending + " ("
                        + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, player_uuid VARCHAR(36) NOT NULL, "
                        + "backup_id BIGINT NOT NULL, mode VARCHAR(16) NOT NULL, requested_by VARCHAR(16), "
                        + "created_at BIGINT NOT NULL, INDEX idx_player (player_uuid)"
                        + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            }
        }
    }

    private static BackupSummary readSummary(ResultSet rows) throws SQLException {
        UUID playerId = parseUuid(rows.getString("player_uuid"));
        if (playerId == null) {
            return null;
        }
        BackupCause cause;
        try {
            cause = BackupCause.valueOf(rows.getString("cause"));
        } catch (IllegalArgumentException | NullPointerException ex) {
            cause = BackupCause.MANUAL;
        }
        return new BackupSummary(
                rows.getLong("id"),
                playerId,
                rows.getString("player_name"),
                rows.getLong("created_at"),
                cause,
                rows.getString("world"),
                rows.getDouble("x"),
                rows.getDouble("y"),
                rows.getDouble("z"),
                rows.getInt("xp_level"),
                rows.getDouble("health"),
                rows.getInt("food"),
                rows.getInt("item_count"),
                rows.getBoolean("has_ender"),
                rows.getString("death_message"),
                rows.getLong("restored_at"),
                rows.getString("restored_by"));
    }

    private static UUID parseUuid(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Driver loadDriver() throws SQLException {
        String[] candidates = settings.dialect() == StorageSettings.Dialect.SQLITE
                ? new String[]{"me.rexsystems.rexInvRestore.libs.sqlite.JDBC", "org.sqlite.JDBC"}
                : new String[]{"com.mysql.cj.jdbc.Driver", "com.mysql.jdbc.Driver"};
        SQLException failure = new SQLException("No JDBC driver found for " + settings.dialect().name().toLowerCase());
        for (String name : candidates) {
            try {
                Class<?> type = Class.forName(name);
                return (Driver) type.getDeclaredConstructor().newInstance();
            } catch (ReflectiveOperationException | LinkageError ex) {
                failure.addSuppressed(ex);
            }
        }
        throw failure;
    }

    public record KnownPlayer(UUID id, String name) {
    }
}

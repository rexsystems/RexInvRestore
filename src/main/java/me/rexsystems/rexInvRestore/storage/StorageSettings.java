package me.rexsystems.rexInvRestore.storage;

import java.io.File;

/**
 * Where backups live. Read once on enable; a change needs a restart.
 */
public record StorageSettings(
        Dialect dialect,
        File sqliteFile,
        String host,
        int port,
        String database,
        String username,
        String password,
        boolean useSsl,
        String properties,
        String tablePrefix
) {

    public enum Dialect {
        SQLITE,
        MYSQL
    }

    public String backupsTable() {
        return tablePrefix + "backups";
    }

    public String pendingTable() {
        return tablePrefix + "pending";
    }
}

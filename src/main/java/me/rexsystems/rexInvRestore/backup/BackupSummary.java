package me.rexsystems.rexInvRestore.backup;

import java.util.UUID;

/**
 * A backup row without its item blobs. Used by the browser.
 */
public record BackupSummary(
        long id,
        UUID playerId,
        String playerName,
        long createdAt,
        BackupCause cause,
        String world,
        double x,
        double y,
        double z,
        int level,
        double health,
        int food,
        int itemCount,
        boolean hasEnderChest,
        String deathMessage,
        long restoredAt,
        String restoredBy
) {

    public boolean restored() {
        return restoredAt > 0L;
    }
}

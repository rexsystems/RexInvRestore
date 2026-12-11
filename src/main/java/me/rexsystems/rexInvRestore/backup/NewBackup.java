package me.rexsystems.rexInvRestore.backup;

import java.util.UUID;

/**
 * A snapshot taken on the player's thread, already encoded and ready to be written.
 */
public record NewBackup(
        UUID playerId,
        String playerName,
        long createdAt,
        BackupCause cause,
        String world,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        int level,
        float exp,
        double health,
        int food,
        int itemCount,
        byte[] inventory,
        byte[] enderChest,
        String deathMessage
) {
}

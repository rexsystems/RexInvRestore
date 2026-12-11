package me.rexsystems.rexInvRestore.backup;

import java.util.UUID;

/**
 * A restore queued for a player who was offline when staff asked for it.
 */
public record PendingRestore(long id, UUID playerId, long backupId, RestoreMode mode, String requestedBy, long createdAt) {
}

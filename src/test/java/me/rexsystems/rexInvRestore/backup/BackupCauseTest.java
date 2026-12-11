package me.rexsystems.rexInvRestore.backup;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackupCauseTest {

    @Test
    void readsConfigKeysAndEnumNames() {
        assertEquals(BackupCause.WORLD_CHANGE, BackupCause.fromKey("world-change").orElseThrow());
        assertEquals(BackupCause.WORLD_CHANGE, BackupCause.fromKey("WORLD_CHANGE").orElseThrow());
        assertEquals(BackupCause.PRE_RESTORE, BackupCause.fromKey(" Pre-Restore ").orElseThrow());
        assertEquals(BackupCause.DEATH, BackupCause.fromKey("death").orElseThrow());
    }

    @Test
    void rejectsUnknownCauses() {
        assertTrue(BackupCause.fromKey("lava").isEmpty());
        assertTrue(BackupCause.fromKey("").isEmpty());
        assertTrue(BackupCause.fromKey(null).isEmpty());
    }

    @Test
    void readsRestoreModes() {
        assertEquals(RestoreMode.ENDER, RestoreMode.fromKey("ENDER").orElseThrow());
        assertTrue(RestoreMode.fromKey("everything").isEmpty());
    }
}

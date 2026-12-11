package me.rexsystems.rexInvRestore.backup;

import java.util.Locale;
import java.util.Optional;

public enum BackupCause {

    DEATH("death"),
    QUIT("quit"),
    JOIN("join"),
    WORLD_CHANGE("world-change"),
    TIMER("timer"),
    SHUTDOWN("shutdown"),
    MANUAL("manual"),
    PRE_RESTORE("pre-restore");

    private final String key;

    BackupCause(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    public static Optional<BackupCause> fromKey(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }
        String normalized = input.trim().toLowerCase(Locale.ROOT).replace('_', '-').replace(' ', '-');
        for (BackupCause cause : values()) {
            if (cause.key.equals(normalized)) {
                return Optional.of(cause);
            }
        }
        return Optional.empty();
    }
}

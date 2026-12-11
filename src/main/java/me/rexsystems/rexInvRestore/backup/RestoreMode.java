package me.rexsystems.rexInvRestore.backup;

import java.util.Locale;
import java.util.Optional;

/**
 * What a restore puts back on the player.
 */
public enum RestoreMode {

    /** Replace inventory, armor and offhand with the backup. */
    INVENTORY("inventory"),
    /** Add the backup's items on top of what the player has. Leftovers drop at their feet. */
    GIVE("give"),
    /** Replace the ender chest with the backup's ender chest. */
    ENDER("ender"),
    /** Set level and progress to the backup's values. */
    XP("xp");

    private final String key;

    RestoreMode(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    public static Optional<RestoreMode> fromKey(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }
        String normalized = input.trim().toLowerCase(Locale.ROOT);
        for (RestoreMode mode : values()) {
            if (mode.key.equals(normalized)) {
                return Optional.of(mode);
            }
        }
        return Optional.empty();
    }
}

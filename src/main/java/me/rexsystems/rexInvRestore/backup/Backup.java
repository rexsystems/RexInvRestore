package me.rexsystems.rexInvRestore.backup;

import org.bukkit.inventory.ItemStack;

/**
 * A full backup with decoded items.
 *
 * @param inventory  the player inventory contents in Bukkit order: 0-35 storage, 36-39 armor (boots to helmet), 40 offhand
 * @param enderChest the ender chest contents, or null when it was not saved
 */
public record Backup(
        BackupSummary summary,
        float exp,
        float yaw,
        float pitch,
        ItemStack[] inventory,
        ItemStack[] enderChest
) {

    public long id() {
        return summary.id();
    }

    public ItemStack item(int index) {
        if (inventory == null || index < 0 || index >= inventory.length) {
            return null;
        }
        return inventory[index];
    }
}

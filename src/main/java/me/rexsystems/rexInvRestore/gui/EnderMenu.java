package me.rexsystems.rexInvRestore.gui;

import me.rexsystems.rexInvRestore.RexInvRestore;
import me.rexsystems.rexInvRestore.backup.Backup;
import me.rexsystems.rexInvRestore.backup.RestoreMode;
import me.rexsystems.rexInvRestore.storage.ItemCodec;
import me.rexsystems.rexInvRestore.util.Placeholders;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Shows the ender chest stored in a backup.
 */
public final class EnderMenu extends Menu {

    private static final int ITEM_SLOTS = 27;

    private final RexInvRestore plugin;
    private final PreviewMenu parent;
    private final Backup backup;

    public EnderMenu(RexInvRestore plugin, Player viewer, PreviewMenu parent) {
        this.plugin = plugin;
        this.parent = parent;
        this.backup = parent.backup();
        Placeholders placeholders = plugin.getBackups().placeholders(backup.summary());
        this.inventory = Bukkit.createInventory(this, 36, plugin.getItems().title("gui.ender.title", placeholders));

        ItemFactory items = plugin.getItems();
        boolean canTake = viewer.hasPermission("rexinvrestore.take");
        List<String> hint = canTake
                ? List.of(plugin.getConfigManager().string("gui.preview.take-hint", ""))
                : List.of();
        ItemStack[] ender = backup.enderChest() == null ? new ItemStack[0] : backup.enderChest();
        for (int slot = 0; slot < Math.min(ITEM_SLOTS, ender.length); slot++) {
            if (!ItemCodec.isEmpty(ender[slot])) {
                inventory.setItem(slot, items.withExtraLore(ender[slot], hint, placeholders));
                actions.put(slot, "item");
            }
        }
        fill(ITEM_SLOTS, 35, items.button("gui.ender.filler", Placeholders.of()));
        place("back", items.slot("gui.ender.back", 27), items.button("gui.ender.back", placeholders));
        place("restore", items.slot("gui.ender.restore", 31), items.button("gui.ender.restore", placeholders));
        if (canTake) {
            place("take-all", items.slot("gui.ender.take-all", 35), items.button("gui.ender.take-all", placeholders));
        }
    }

    @Override
    public void click(Player viewer, int slot, ClickType click) {
        String action = action(slot);
        if (action == null) {
            return;
        }
        ItemStack[] ender = backup.enderChest() == null ? new ItemStack[0] : backup.enderChest();
        switch (action) {
            case "item" -> {
                if (viewer.hasPermission("rexinvrestore.take") && slot < ender.length && !ItemCodec.isEmpty(ender[slot])) {
                    parent.giveToViewer(viewer, new ItemStack[]{ender[slot]});
                }
            }
            case "back" -> parent.open(viewer);
            case "restore" -> {
                if (click.isShiftClick() && viewer.hasPermission("rexinvrestore.enderchest")) {
                    plugin.getBackups().requestRestore(viewer, backup, RestoreMode.ENDER);
                    viewer.closeInventory();
                }
            }
            case "take-all" -> {
                if (viewer.hasPermission("rexinvrestore.take")) {
                    parent.giveToViewer(viewer, ender);
                }
            }
            default -> {
            }
        }
    }
}

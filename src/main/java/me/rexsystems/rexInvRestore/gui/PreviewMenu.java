package me.rexsystems.rexInvRestore.gui;

import me.rexsystems.rexInvRestore.RexInvRestore;
import me.rexsystems.rexInvRestore.backup.Backup;
import me.rexsystems.rexInvRestore.backup.RestoreMode;
import me.rexsystems.rexInvRestore.storage.ItemCodec;
import me.rexsystems.rexInvRestore.util.Placeholders;
import me.rexsystems.rexInvRestore.util.SchedulerUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Shows one backup the way the player's inventory looked, with the restore buttons underneath.
 */
public final class PreviewMenu extends Menu {

    private final RexInvRestore plugin;
    private final Backup backup;
    private final BrowserMenu parent;
    private final Placeholders placeholders;

    public PreviewMenu(RexInvRestore plugin, Player viewer, Backup backup, BrowserMenu parent) {
        this.plugin = plugin;
        this.backup = backup;
        this.parent = parent;
        this.placeholders = plugin.getBackups().placeholders(backup.summary());
        this.inventory = Bukkit.createInventory(this, PreviewLayout.SIZE,
                plugin.getItems().title("gui.preview.title", placeholders));
        render(viewer);
    }

    public Backup backup() {
        return backup;
    }

    private void render(Player viewer) {
        ItemFactory items = plugin.getItems();
        inventory.clear();
        actions.clear();
        boolean canTake = viewer.hasPermission("rexinvrestore.take");
        List<String> hint = canTake
                ? List.of(plugin.getConfigManager().string("gui.preview.take-hint", ""))
                : List.of();
        Material emptyMaterial = ItemFactory.material(
                plugin.getConfigManager().string("gui.preview.empty-equipment.material", "LIGHT_GRAY_STAINED_GLASS_PANE"),
                Material.LIGHT_GRAY_STAINED_GLASS_PANE);

        for (int slot = 0; slot <= PreviewLayout.LAST_ITEM_SLOT; slot++) {
            ItemStack stack = backup.item(PreviewLayout.inventoryIndex(slot));
            if (!ItemCodec.isEmpty(stack)) {
                inventory.setItem(slot, items.withExtraLore(stack, hint, placeholders));
                actions.put(slot, "item");
                continue;
            }
            String equipment = PreviewLayout.equipmentKey(slot);
            if (equipment != null) {
                String name = plugin.getConfigManager().string("gui.preview.empty-equipment." + equipment, "");
                inventory.setItem(slot, items.named(new ItemStack(emptyMaterial), name, List.of(), placeholders));
            }
        }

        ItemStack filler = items.button("gui.preview.filler", Placeholders.of());
        fill(PreviewLayout.LAST_ITEM_SLOT + 1, PreviewLayout.SIZE - 1, filler);

        place("back", items.slot("gui.preview.back", 45), items.button("gui.preview.back", placeholders));
        place("info", items.slot("gui.preview.info", 46), items.button("gui.preview.info", placeholders));
        if (viewer.hasPermission("rexinvrestore.restore")) {
            place("restore", items.slot("gui.preview.restore", 47), items.button("gui.preview.restore", placeholders));
        }
        if (viewer.hasPermission("rexinvrestore.give")) {
            place("give", items.slot("gui.preview.give", 48), items.button("gui.preview.give", placeholders));
        }
        if (viewer.hasPermission("rexinvrestore.xp")) {
            place("xp", items.slot("gui.preview.xp", 49), items.button("gui.preview.xp", placeholders));
        }
        if (viewer.hasPermission("rexinvrestore.enderchest")) {
            if (backup.enderChest() != null) {
                place("ender", items.slot("gui.preview.ender", 50), items.button("gui.preview.ender", placeholders));
            } else {
                place("none", items.slot("gui.preview.ender-missing", 50), items.button("gui.preview.ender-missing", placeholders));
            }
        }
        if (viewer.hasPermission("rexinvrestore.teleport")) {
            place("teleport", items.slot("gui.preview.teleport", 51), items.button("gui.preview.teleport", placeholders));
        }
        if (canTake) {
            place("take-all", items.slot("gui.preview.take-all", 52), items.button("gui.preview.take-all", placeholders));
        }
        if (viewer.hasPermission("rexinvrestore.delete")) {
            place("delete", items.slot("gui.preview.delete", 53), items.button("gui.preview.delete", placeholders));
        }
    }

    @Override
    public void click(Player viewer, int slot, ClickType click) {
        String action = action(slot);
        if (action == null) {
            return;
        }
        switch (action) {
            case "item" -> takeOne(viewer, slot);
            case "back" -> back(viewer);
            case "restore" -> {
                if (click.isShiftClick() && viewer.hasPermission("rexinvrestore.restore")) {
                    plugin.getBackups().requestRestore(viewer, backup, RestoreMode.INVENTORY);
                    viewer.closeInventory();
                }
            }
            case "give" -> {
                if (click.isShiftClick() && viewer.hasPermission("rexinvrestore.give")) {
                    plugin.getBackups().requestRestore(viewer, backup, RestoreMode.GIVE);
                    viewer.closeInventory();
                }
            }
            case "xp" -> {
                if (viewer.hasPermission("rexinvrestore.xp")) {
                    plugin.getBackups().requestRestore(viewer, backup, RestoreMode.XP);
                }
            }
            case "ender" -> {
                if (viewer.hasPermission("rexinvrestore.enderchest") && backup.enderChest() != null) {
                    new EnderMenu(plugin, viewer, this).open(viewer);
                }
            }
            case "teleport" -> teleport(viewer);
            case "take-all" -> {
                if (viewer.hasPermission("rexinvrestore.take")) {
                    giveToViewer(viewer, backup.inventory());
                }
            }
            case "delete" -> {
                if (click.isShiftClick() && viewer.hasPermission("rexinvrestore.delete")) {
                    delete(viewer);
                }
            }
            default -> {
            }
        }
    }

    void back(Player viewer) {
        if (parent != null) {
            parent.refresh(viewer);
        } else {
            viewer.closeInventory();
        }
    }

    private void takeOne(Player viewer, int slot) {
        if (!viewer.hasPermission("rexinvrestore.take")) {
            return;
        }
        ItemStack stack = backup.item(PreviewLayout.inventoryIndex(slot));
        if (!ItemCodec.isEmpty(stack)) {
            giveToViewer(viewer, new ItemStack[]{stack});
        }
    }

    void giveToViewer(Player viewer, ItemStack[] stacks) {
        int[] result = plugin.getBackups().giveCopies(viewer, stacks);
        if (result[0] > 0) {
            plugin.getMessages().send(viewer, "taken", Placeholders.of("amount", String.valueOf(result[0])));
        }
        if (result[1] > 0) {
            plugin.getMessages().send(viewer, "taken-dropped", Placeholders.of("amount", String.valueOf(result[1])));
        }
    }

    private void teleport(Player viewer) {
        if (!viewer.hasPermission("rexinvrestore.teleport")) {
            return;
        }
        World world = backup.summary().world() == null ? null : Bukkit.getWorld(backup.summary().world());
        if (world == null) {
            plugin.getMessages().send(viewer, "teleport-failed", placeholders);
            return;
        }
        Location location = new Location(world, backup.summary().x(), backup.summary().y(), backup.summary().z(),
                backup.yaw(), backup.pitch());
        viewer.closeInventory();
        viewer.teleportAsync(location).thenAccept(done -> {
            if (Boolean.TRUE.equals(done)) {
                plugin.getMessages().send(viewer, "teleported", placeholders);
            }
        });
    }

    private void delete(Player viewer) {
        long id = backup.id();
        plugin.getBackups().delete(id).whenComplete((removed, error) -> SchedulerUtils.runForPlayer(plugin, viewer, () -> {
            if (error != null) {
                plugin.getMessages().send(viewer, "storage-error");
                return;
            }
            plugin.getMessages().send(viewer, "deleted", Placeholders.of("id", String.valueOf(id)));
            back(viewer);
        }));
    }
}

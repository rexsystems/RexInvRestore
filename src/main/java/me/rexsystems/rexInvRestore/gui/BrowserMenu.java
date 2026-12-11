package me.rexsystems.rexInvRestore.gui;

import me.rexsystems.rexInvRestore.RexInvRestore;
import me.rexsystems.rexInvRestore.backup.BackupCause;
import me.rexsystems.rexInvRestore.backup.BackupSummary;
import me.rexsystems.rexInvRestore.storage.BackupRepository;
import me.rexsystems.rexInvRestore.util.Placeholders;
import me.rexsystems.rexInvRestore.util.SchedulerUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Lists one player's backups, newest first, 45 per page.
 */
public final class BrowserMenu extends Menu {

    private static final int PAGE_SIZE = 45;

    private final RexInvRestore plugin;
    private final UUID targetId;
    private final String targetName;
    private List<BackupSummary> all;
    private BackupCause filter;
    private int page;

    private BrowserMenu(RexInvRestore plugin, UUID targetId, String targetName, List<BackupSummary> all, BackupCause filter) {
        this.plugin = plugin;
        this.targetId = targetId;
        this.targetName = targetName;
        this.all = all;
        this.filter = filter;
        this.inventory = Bukkit.createInventory(this, 54,
                plugin.getItems().title("gui.browser.title", Placeholders.of("player", targetName)));
        render();
    }

    /**
     * Reads the player's backups and opens the browser for the viewer.
     */
    public static void open(RexInvRestore plugin, Player viewer, BackupRepository.KnownPlayer target, BackupCause filter) {
        plugin.getMessages().send(viewer, "loading", Placeholders.of("player", target.name()));
        plugin.getBackups().list(target.id()).whenComplete((list, error) -> SchedulerUtils.runForPlayer(plugin, viewer, () -> {
            if (error != null || list == null) {
                plugin.getMessages().send(viewer, "storage-error");
                return;
            }
            if (!viewer.isOnline()) {
                return;
            }
            new BrowserMenu(plugin, target.id(), target.name(), list, filter).open(viewer);
        }));
    }

    /**
     * Reads the list again and reopens it, for example after a restore or a delete.
     */
    public void refresh(Player viewer) {
        plugin.getBackups().list(targetId).whenComplete((list, error) -> SchedulerUtils.runForPlayer(plugin, viewer, () -> {
            if (error == null && list != null) {
                this.all = list;
            }
            render();
            if (viewer.isOnline()) {
                open(viewer);
            }
        }));
    }

    private List<BackupSummary> shown() {
        if (filter == null) {
            return all;
        }
        List<BackupSummary> result = new ArrayList<>();
        for (BackupSummary summary : all) {
            if (summary.cause() == filter) {
                result.add(summary);
            }
        }
        return result;
    }

    private int pages() {
        return Math.max(1, (shown().size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private void render() {
        ItemFactory items = plugin.getItems();
        inventory.clear();
        actions.clear();
        List<BackupSummary> shown = shown();
        page = Math.max(0, Math.min(page, pages() - 1));

        int start = page * PAGE_SIZE;
        for (int slot = 0; slot < PAGE_SIZE && start + slot < shown.size(); slot++) {
            BackupSummary summary = shown.get(start + slot);
            Material icon = ItemFactory.material(
                    plugin.getConfigManager().string("gui.browser.cause-icons." + summary.cause().key(), "CHEST"),
                    Material.CHEST);
            place("entry", slot, items.button("gui.browser.entry", icon, plugin.getBackups().placeholders(summary)));
        }

        fill(45, 53, items.button("gui.browser.filler", Placeholders.of()));
        Placeholders placeholders = Placeholders.of(
                "player", targetName,
                "page", String.valueOf(page + 1),
                "pages", String.valueOf(pages()),
                "total", String.valueOf(all.size()),
                "shown", String.valueOf(shown.size()),
                "filter", filter == null
                        ? plugin.getConfigManager().message("filter-all")
                        : plugin.getConfigManager().causeName(filter));
        placeholders.putFormatted("status", plugin.getConfigManager().message(
                Bukkit.getPlayer(targetId) != null ? "status-online" : "status-offline"));

        if (shown.isEmpty()) {
            place("none", items.slot("gui.browser.empty", 22), items.button("gui.browser.empty", placeholders));
        }
        if (page > 0) {
            place("previous", items.slot("gui.browser.previous", 45), items.button("gui.browser.previous", placeholders));
        }
        if (page + 1 < pages()) {
            place("next", items.slot("gui.browser.next", 53), items.button("gui.browser.next", placeholders));
        }
        place("filter", items.slot("gui.browser.filter", 47), items.button("gui.browser.filter", placeholders));
        place("refresh", items.slot("gui.browser.refresh", 51), items.button("gui.browser.refresh", placeholders));
        ItemStack head = items.button("gui.browser.info", placeholders);
        if (head.getItemMeta() instanceof SkullMeta skull) {
            skull.setOwningPlayer(Bukkit.getOfflinePlayer(targetId));
            head.setItemMeta(skull);
        }
        place("info", items.slot("gui.browser.info", 49), head);
    }

    @Override
    public void click(Player viewer, int slot, ClickType click) {
        String action = action(slot);
        if (action == null) {
            return;
        }
        switch (action) {
            case "entry" -> openEntry(viewer, page * PAGE_SIZE + slot);
            case "previous" -> {
                page--;
                render();
            }
            case "next" -> {
                page++;
                render();
            }
            case "filter" -> {
                filter = click.isRightClick() ? null : nextFilter(filter);
                page = 0;
                render();
            }
            case "refresh" -> refresh(viewer);
            default -> {
            }
        }
    }

    private void openEntry(Player viewer, int index) {
        List<BackupSummary> shown = shown();
        if (index < 0 || index >= shown.size()) {
            return;
        }
        long id = shown.get(index).id();
        plugin.getBackups().load(id).whenComplete((backup, error) -> SchedulerUtils.runForPlayer(plugin, viewer, () -> {
            if (error != null || backup == null) {
                plugin.getMessages().send(viewer, "storage-error");
                return;
            }
            if (backup.isEmpty()) {
                plugin.getMessages().send(viewer, "unknown-backup", Placeholders.of("id", String.valueOf(id)));
                refresh(viewer);
                return;
            }
            if (viewer.isOnline()) {
                new PreviewMenu(plugin, viewer, backup.get(), this).open(viewer);
            }
        }));
    }

    private static BackupCause nextFilter(BackupCause current) {
        BackupCause[] causes = BackupCause.values();
        if (current == null) {
            return causes[0];
        }
        int next = current.ordinal() + 1;
        return next >= causes.length ? null : causes[next];
    }
}

package me.rexsystems.rexInvRestore.listener;

import me.rexsystems.rexInvRestore.RexInvRestore;
import me.rexsystems.rexInvRestore.backup.BackupCause;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Takes automatic backups. Each event already runs on the player's own thread, Folia included.
 */
public final class BackupListener implements Listener {

    private final RexInvRestore plugin;

    public BackupListener(RexInvRestore plugin) {
        this.plugin = plugin;
    }

    // LOWEST so the items are read before graves, keep-inventory or drop plugins touch them.
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Component message = event.deathMessage();
        String text = message == null ? null : PlainTextComponentSerializer.plainText().serialize(message);
        plugin.getBackups().capture(player, BackupCause.DEATH, text);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        plugin.getBackups().capture(player, BackupCause.QUIT, null);
        plugin.getBackups().forget(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getBackups().capture(player, BackupCause.JOIN, null);
        plugin.getBackups().applyPending(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        plugin.getBackups().capture(event.getPlayer(), BackupCause.WORLD_CHANGE, null);
    }
}

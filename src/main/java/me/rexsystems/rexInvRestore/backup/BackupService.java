package me.rexsystems.rexInvRestore.backup;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import me.rexsystems.rexInvRestore.RexInvRestore;
import me.rexsystems.rexInvRestore.config.ConfigManager;
import me.rexsystems.rexInvRestore.storage.BackupRepository;
import me.rexsystems.rexInvRestore.storage.ItemCodec;
import me.rexsystems.rexInvRestore.util.Messages;
import me.rexsystems.rexInvRestore.util.Placeholders;
import me.rexsystems.rexInvRestore.util.SchedulerUtils;
import me.rexsystems.rexInvRestore.util.TimeFormat;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Takes snapshots on the player's own thread and does every database call on one background thread.
 */
public final class BackupService {

    private final RexInvRestore plugin;
    private final BackupRepository repository;
    private final ExecutorService executor;
    private final Map<UUID, Integer> lastHashes = new ConcurrentHashMap<>();
    private ScheduledTask timerTask;
    private ScheduledTask cleanupTask;

    public BackupService(RexInvRestore plugin, BackupRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "RexInvRestore-Storage");
            thread.setDaemon(true);
            return thread;
        });
    }

    private ConfigManager config() {
        return plugin.getConfigManager();
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    // ------------------------------------------------------------------ tasks

    public void startTasks() {
        stopTasks();
        int timer = config().timerMinutes();
        if (timer > 0 && config().causeEnabled(BackupCause.TIMER)) {
            long period = timer * 60L * 20L;
            timerTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> runTimer(), period, period);
        }
        long cleanup = config().cleanupIntervalMinutes();
        cleanupTask = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, task -> cleanupOld(), 1L, cleanup, TimeUnit.MINUTES);
    }

    public void stopTasks() {
        if (timerTask != null) {
            timerTask.cancel();
            timerTask = null;
        }
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
    }

    private void runTimer() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            SchedulerUtils.runForPlayer(plugin, player, () -> {
                if (player.isOnline()) {
                    capture(player, BackupCause.TIMER, null);
                }
            });
        }
    }

    private void cleanupOld() {
        int days = config().maxAgeDays();
        if (days <= 0) {
            return;
        }
        long cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days);
        async(() -> repository.deleteOlderThan(cutoff)).thenAccept(removed -> {
            if (removed != null && removed > 0) {
                plugin.getLogger().info("Removed " + removed + " backup(s) older than " + days + " day(s).");
            }
        });
    }

    // --------------------------------------------------------------- snapshots

    /**
     * Takes a backup. Call it on the player's thread.
     *
     * @return the new backup id, or null when the backup was skipped
     */
    public CompletableFuture<Long> capture(Player player, BackupCause cause, String deathMessage) {
        boolean forced = cause == BackupCause.MANUAL;
        if (!forced && !config().causeEnabled(cause)) {
            return CompletableFuture.completedFuture(null);
        }
        if (!forced && cause != BackupCause.PRE_RESTORE && config().worldDisabled(player.getWorld().getName())) {
            return CompletableFuture.completedFuture(null);
        }
        NewBackup backup;
        try {
            backup = snapshot(player, cause, deathMessage);
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Could not read the inventory of " + player.getName(), ex);
            return CompletableFuture.failedFuture(ex);
        }
        boolean empty = backup.itemCount() == 0;
        if (empty && config().skipEmpty() && cause != BackupCause.DEATH && !forced) {
            return CompletableFuture.completedFuture(null);
        }
        int hash = Arrays.hashCode(backup.inventory()) * 31 + (backup.enderChest() == null ? 0 : Arrays.hashCode(backup.enderChest()));
        Integer previous = lastHashes.put(player.getUniqueId(), hash);
        if (cause == BackupCause.TIMER && config().timerSkipUnchanged() && previous != null && previous == hash) {
            return CompletableFuture.completedFuture(null);
        }
        int keep = config().maxPerPlayer(cause);
        return async(() -> {
            long id = repository.insert(backup);
            if (keep > 0) {
                repository.trim(backup.playerId(), cause, keep);
            }
            return id;
        });
    }

    /**
     * Takes and writes a backup right away, on the calling thread. Only for shutdown.
     */
    public void captureBlocking(Player player, BackupCause cause) {
        try {
            NewBackup backup = snapshot(player, cause, null);
            if (backup.itemCount() == 0 && config().skipEmpty()) {
                return;
            }
            repository.insert(backup);
            int keep = config().maxPerPlayer(cause);
            if (keep > 0) {
                repository.trim(backup.playerId(), cause, keep);
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Could not save the shutdown backup of " + player.getName(), ex);
        }
    }

    public void forget(UUID playerId) {
        lastHashes.remove(playerId);
    }

    private NewBackup snapshot(Player player, BackupCause cause, String deathMessage) throws Exception {
        ItemStack[] contents = ItemCodec.copy(player.getInventory().getContents());
        byte[] inventory = ItemCodec.encode(contents);
        byte[] ender = config().saveEnderChest()
                ? ItemCodec.encode(ItemCodec.copy(player.getEnderChest().getContents()))
                : null;
        Location location = player.getLocation();
        return new NewBackup(
                player.getUniqueId(),
                player.getName(),
                System.currentTimeMillis(),
                cause,
                location.getWorld() == null ? "" : location.getWorld().getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch(),
                player.getLevel(),
                player.getExp(),
                player.getHealth(),
                player.getFoodLevel(),
                ItemCodec.countItems(contents),
                inventory,
                ender,
                deathMessage == null || deathMessage.isBlank() ? null : deathMessage);
    }

    // ----------------------------------------------------------------- queries

    public CompletableFuture<List<BackupSummary>> list(UUID playerId) {
        int limit = config().browserMaxEntries();
        return async(() -> repository.list(playerId, limit));
    }

    public CompletableFuture<Optional<Backup>> load(long id) {
        return async(() -> repository.load(id));
    }

    public CompletableFuture<Optional<BackupSummary>> latest(UUID playerId, BackupCause cause) {
        return async(() -> repository.latest(playerId, cause));
    }

    public CompletableFuture<Boolean> delete(long id) {
        return async(() -> repository.delete(id));
    }

    public CompletableFuture<Integer> purge(UUID playerId) {
        lastHashes.remove(playerId);
        return async(() -> repository.deleteAll(playerId));
    }

    /**
     * Finds a player by name: online first, then the newest backup with that name, then the server's cache.
     */
    public CompletableFuture<Optional<BackupRepository.KnownPlayer>> findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return CompletableFuture.completedFuture(Optional.of(new BackupRepository.KnownPlayer(online.getUniqueId(), online.getName())));
        }
        return async(() -> repository.findByName(name)).thenApply(found -> {
            if (found.isPresent()) {
                return found;
            }
            OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
            if (cached != null && cached.getName() != null) {
                return Optional.of(new BackupRepository.KnownPlayer(cached.getUniqueId(), cached.getName()));
            }
            return Optional.empty();
        });
    }

    // ---------------------------------------------------------------- restores

    /**
     * Restores a backup for its owner. Runs on the owner's thread when online, or queues it when offline.
     */
    public void requestRestore(CommandSender staff, Backup backup, RestoreMode mode) {
        BackupSummary summary = backup.summary();
        Placeholders placeholders = Placeholders.of(
                "player", summary.playerName(),
                "id", String.valueOf(summary.id()),
                "what", whatName(mode));
        if (mode == RestoreMode.ENDER && backup.enderChest() == null) {
            messages().send(staff, "no-ender");
            return;
        }
        String staffName = staff.getName();
        Player target = Bukkit.getPlayer(summary.playerId());
        if (target != null) {
            SchedulerUtils.runForPlayer(plugin, target, () -> {
                if (!target.isOnline()) {
                    queue(staff, backup, mode, placeholders);
                    return;
                }
                apply(target, backup, mode, staffName);
                messages().send(staff, "restored", placeholders);
            });
            return;
        }
        queue(staff, backup, mode, placeholders);
    }

    private void queue(CommandSender staff, Backup backup, RestoreMode mode, Placeholders placeholders) {
        if (!config().queueOffline()) {
            messages().send(staff, "offline", placeholders);
            return;
        }
        BackupSummary summary = backup.summary();
        String staffName = staff.getName();
        async(() -> {
            repository.addPending(summary.playerId(), summary.id(), mode, staffName, System.currentTimeMillis());
            return true;
        }).whenComplete((ok, error) -> {
            if (error != null) {
                messages().send(staff, "storage-error");
                return;
            }
            messages().send(staff, "queued", placeholders);
        });
    }

    /**
     * Puts a backup back on a player. Call it on the player's thread.
     */
    public void apply(Player target, Backup backup, RestoreMode mode, String staffName) {
        if (mode == RestoreMode.INVENTORY || mode == RestoreMode.ENDER) {
            capture(target, BackupCause.PRE_RESTORE, null);
        }
        switch (mode) {
            case INVENTORY -> {
                ItemStack[] contents = sized(backup.inventory(), target.getInventory().getSize());
                target.getInventory().setContents(contents);
                if (config().inventoryIncludesXp()) {
                    restoreXp(target, backup);
                }
            }
            case GIVE -> giveCopies(target, backup.inventory());
            case ENDER -> {
                ItemStack[] ender = sized(backup.enderChest(), target.getEnderChest().getSize());
                target.getEnderChest().setContents(ender);
            }
            case XP -> restoreXp(target, backup);
        }
        target.updateInventory();
        playRestoreSound(target);
        String what = whatName(mode);
        if (config().notifyPlayer()) {
            messages().send(target, "restored-target", Placeholders.of("what", what, "staff", staffName));
        }
        long id = backup.id();
        async(() -> {
            repository.markRestored(id, staffName, System.currentTimeMillis());
            return true;
        });
    }

    /**
     * Applies restores that staff queued while the player was offline. Call it on join.
     */
    public void applyPending(Player player) {
        UUID playerId = player.getUniqueId();
        async(() -> {
            List<PendingRestore> pending = repository.claimPending(playerId);
            List<LoadedPending> loaded = new java.util.ArrayList<>();
            for (PendingRestore restore : pending) {
                repository.load(restore.backupId()).ifPresent(backup -> loaded.add(new LoadedPending(restore, backup)));
            }
            return loaded;
        }).thenAccept(loaded -> {
            if (loaded == null || loaded.isEmpty()) {
                return;
            }
            SchedulerUtils.runForPlayerLater(plugin, player, () -> {
                if (!player.isOnline()) {
                    return;
                }
                for (LoadedPending entry : loaded) {
                    String staff = entry.restore().requestedBy() == null ? "?" : entry.restore().requestedBy();
                    apply(player, entry.backup(), entry.restore().mode(), staff);
                    messages().broadcast("rexinvrestore.notify", "queued-applied", Placeholders.of(
                            "player", player.getName(),
                            "what", whatName(entry.restore().mode()),
                            "id", String.valueOf(entry.backup().id()),
                            "staff", staff));
                }
            }, 20L);
        });
    }

    /**
     * Gives copies of items to a player and drops what does not fit.
     *
     * @return {added, dropped}
     */
    public int[] giveCopies(Player player, ItemStack[] items) {
        int added = 0;
        int dropped = 0;
        if (items == null) {
            return new int[]{0, 0};
        }
        for (ItemStack stack : items) {
            if (ItemCodec.isEmpty(stack)) {
                continue;
            }
            ItemStack copy = stack.clone();
            int amount = copy.getAmount();
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(copy);
            int left = 0;
            for (ItemStack leftover : leftovers.values()) {
                left += leftover.getAmount();
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            added += amount - left;
            dropped += left;
        }
        return new int[]{added, dropped};
    }

    private void restoreXp(Player target, Backup backup) {
        target.setLevel(Math.max(0, backup.summary().level()));
        target.setExp(Math.max(0F, Math.min(0.9999F, backup.exp())));
    }

    private void playRestoreSound(Player player) {
        if (!config().restoreSoundEnabled()) {
            return;
        }
        String name = config().restoreSound();
        if (name.isEmpty()) {
            return;
        }
        try {
            player.playSound(Sound.sound(Key.key(name), Sound.Source.MASTER,
                    config().restoreSoundVolume(), config().restoreSoundPitch()));
        } catch (Exception ignored) {
            // An invalid sound name should never block a restore.
        }
    }

    private static ItemStack[] sized(ItemStack[] source, int size) {
        ItemStack[] result = new ItemStack[size];
        if (source == null) {
            return result;
        }
        for (int i = 0; i < Math.min(size, source.length); i++) {
            result[i] = source[i] == null ? null : source[i].clone();
        }
        return result;
    }

    // ----------------------------------------------------------------- helpers

    public String whatName(RestoreMode mode) {
        return config().message("what-" + mode.key());
    }

    public String formatDate(long millis) {
        return config().dateFormatter().format(Instant.ofEpochMilli(millis));
    }

    public String formatAgo(long millis) {
        return TimeFormat.ago(System.currentTimeMillis() - millis,
                config().timeUnit("days"), config().timeUnit("hours"),
                config().timeUnit("minutes"), config().timeUnit("seconds"));
    }

    /**
     * Placeholders shared by the browser, the preview and messages.
     */
    public Placeholders placeholders(BackupSummary summary) {
        Placeholders placeholders = Placeholders.of(
                "id", String.valueOf(summary.id()),
                "player", summary.playerName(),
                "cause", config().causeName(summary.cause()),
                "date", formatDate(summary.createdAt()),
                "ago", formatAgo(summary.createdAt()),
                "world", summary.world() == null ? "" : summary.world(),
                "x", String.valueOf((long) Math.floor(summary.x())),
                "y", String.valueOf((long) Math.floor(summary.y())),
                "z", String.valueOf((long) Math.floor(summary.z())),
                "level", String.valueOf(summary.level()),
                "items", String.valueOf(summary.itemCount()),
                "health", TimeFormat.number(summary.health()),
                "food", String.valueOf(summary.food()),
                "death-message", summary.deathMessage() == null ? "" : summary.deathMessage());
        placeholders.putFormatted("ender", config().message(summary.hasEnderChest() ? "ender-yes" : "ender-no"));
        if (summary.restored()) {
            placeholders.putFormatted("restored", Placeholders.of(
                    "staff", summary.restoredBy() == null ? "?" : summary.restoredBy(),
                    "date", formatDate(summary.restoredAt())).fill(config().message("restored-yes")));
        } else {
            placeholders.putFormatted("restored", config().message("restored-no"));
        }
        return placeholders;
    }

    public <T> CompletableFuture<T> async(Callable<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    future.complete(work.call());
                } catch (Throwable error) {
                    plugin.getLogger().log(Level.WARNING, "Storage task failed", error);
                    future.completeExceptionally(error);
                }
            });
        } catch (Exception rejected) {
            future.completeExceptionally(rejected);
        }
        return future;
    }

    public void shutdown(boolean shutdownBackups) {
        stopTasks();
        executor.shutdown();
        try {
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("Some backup writes did not finish within 15 seconds.");
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        if (shutdownBackups && config().causeEnabled(BackupCause.SHUTDOWN)) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (config().worldDisabled(player.getWorld().getName())) {
                    continue;
                }
                captureBlocking(player, BackupCause.SHUTDOWN);
            }
        }
        repository.close();
    }

    private record LoadedPending(PendingRestore restore, Backup backup) {
    }
}

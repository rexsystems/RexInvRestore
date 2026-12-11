package me.rexsystems.rexInvRestore.command;

import me.rexsystems.rexInvRestore.RexInvRestore;
import me.rexsystems.rexInvRestore.backup.Backup;
import me.rexsystems.rexInvRestore.backup.BackupCause;
import me.rexsystems.rexInvRestore.backup.BackupSummary;
import me.rexsystems.rexInvRestore.backup.RestoreMode;
import me.rexsystems.rexInvRestore.gui.BrowserMenu;
import me.rexsystems.rexInvRestore.storage.BackupRepository;
import me.rexsystems.rexInvRestore.util.Messages;
import me.rexsystems.rexInvRestore.util.Placeholders;
import me.rexsystems.rexInvRestore.util.SchedulerUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public final class InvRestoreCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of("help", "view", "save", "restore", "purge", "reload");

    private final RexInvRestore plugin;

    public InvRestoreCommand(RexInvRestore plugin) {
        this.plugin = plugin;
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            messages().sendHelp(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "view" -> view(sender, Arrays.copyOfRange(args, 1, args.length));
            case "save" -> save(sender, args);
            case "restore" -> restore(sender, args);
            case "purge" -> purge(sender, args);
            case "reload" -> reload(sender);
            default -> view(sender, args);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>(SUBCOMMANDS);
            if (sender.hasPermission("rexinvrestore.view")) {
                options.addAll(onlineNames());
            }
            return filter(options, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && List.of("view", "save", "restore", "purge").contains(sub)) {
            List<String> names = onlineNames();
            if (sub.equals("save")) {
                names.add("*");
            }
            return filter(names, args[1]);
        }
        if (args.length == 3 && sub.equals("view")) {
            return filter(causeKeys(), args[2]);
        }
        if (args.length == 3 && sub.equals("restore")) {
            return filter(List.of("latest"), args[2]);
        }
        if (args.length == 4 && sub.equals("restore")) {
            List<String> modes = new ArrayList<>();
            for (RestoreMode mode : RestoreMode.values()) {
                modes.add(mode.key());
            }
            return filter(modes, args[3]);
        }
        if (args.length == 3 && sub.equals("purge")) {
            return filter(List.of("confirm"), args[2]);
        }
        return List.of();
    }

    private void view(CommandSender sender, String[] args) {
        if (!(sender instanceof Player viewer)) {
            messages().send(sender, "players-only");
            return;
        }
        if (!viewer.hasPermission("rexinvrestore.view")) {
            messages().send(sender, "no-permission");
            return;
        }
        if (args.length < 1) {
            messages().send(sender, "usage-view");
            return;
        }
        BackupCause filter = null;
        if (args.length >= 2) {
            Optional<BackupCause> cause = BackupCause.fromKey(args[1]);
            if (cause.isEmpty()) {
                messages().send(sender, "unknown-cause", Placeholders.of("cause", args[1]));
                return;
            }
            filter = cause.get();
        }
        BackupCause chosen = filter;
        String name = args[0];
        resolve(sender, name, target -> BrowserMenu.open(plugin, viewer, target, chosen));
    }

    private void save(CommandSender sender, String[] args) {
        if (!sender.hasPermission("rexinvrestore.save")) {
            messages().send(sender, "no-permission");
            return;
        }
        if (args.length < 2) {
            messages().send(sender, "usage-save");
            return;
        }
        if (args[1].equals("*")) {
            List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
            messages().send(sender, "saved-all", Placeholders.of("count", String.valueOf(players.size())));
            for (Player player : players) {
                SchedulerUtils.runForPlayer(plugin, player, () -> plugin.getBackups().capture(player, BackupCause.MANUAL, null));
            }
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            messages().send(sender, "save-offline", Placeholders.of("player", args[1]));
            return;
        }
        SchedulerUtils.runForPlayer(plugin, target, () -> {
            CompletableFuture<Long> future = plugin.getBackups().capture(target, BackupCause.MANUAL, null);
            future.whenComplete((id, error) -> {
                if (error != null || id == null) {
                    messages().send(sender, "save-failed", Placeholders.of("player", target.getName()));
                    return;
                }
                messages().send(sender, "saved", Placeholders.of(
                        "player", target.getName(),
                        "id", id < 0 ? "?" : String.valueOf(id)));
            });
        });
    }

    private void restore(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages().send(sender, "usage-restore");
            return;
        }
        RestoreMode mode = RestoreMode.INVENTORY;
        if (args.length >= 4) {
            Optional<RestoreMode> parsed = RestoreMode.fromKey(args[3]);
            if (parsed.isEmpty()) {
                messages().send(sender, "unknown-mode", Placeholders.of("mode", args[3]));
                return;
            }
            mode = parsed.get();
        }
        if (!sender.hasPermission(permissionFor(mode))) {
            messages().send(sender, "no-permission");
            return;
        }
        String selector = args.length >= 3 ? args[2] : "latest";
        long id;
        if (selector.equalsIgnoreCase("latest")) {
            id = -1L;
        } else {
            try {
                id = Long.parseLong(selector.startsWith("#") ? selector.substring(1) : selector);
            } catch (NumberFormatException ex) {
                messages().send(sender, "usage-restore");
                return;
            }
        }
        RestoreMode chosen = mode;
        long wanted = id;
        resolve(sender, args[1], target -> {
            CompletableFuture<Optional<BackupSummary>> summary = wanted < 0
                    ? plugin.getBackups().latest(target.id(), BackupCause.DEATH)
                    .thenCompose(found -> found.isPresent()
                            ? CompletableFuture.completedFuture(found)
                            : plugin.getBackups().latest(target.id(), null))
                    : CompletableFuture.completedFuture(Optional.empty());
            summary.thenCompose(found -> {
                long backupId = wanted < 0 ? found.map(BackupSummary::id).orElse(-1L) : wanted;
                if (backupId < 0) {
                    return CompletableFuture.completedFuture(Optional.<Backup>empty());
                }
                return plugin.getBackups().load(backupId);
            }).whenComplete((backup, error) -> {
                if (error != null) {
                    messages().send(sender, "storage-error");
                    return;
                }
                if (backup == null || backup.isEmpty()) {
                    if (wanted < 0) {
                        messages().send(sender, "no-backups", Placeholders.of("player", target.name()));
                    } else {
                        messages().send(sender, "unknown-backup", Placeholders.of("id", String.valueOf(wanted)));
                    }
                    return;
                }
                if (!backup.get().summary().playerId().equals(target.id())) {
                    messages().send(sender, "unknown-backup", Placeholders.of("id", String.valueOf(wanted)));
                    return;
                }
                plugin.getBackups().requestRestore(sender, backup.get(), chosen);
            });
        });
    }

    private void purge(CommandSender sender, String[] args) {
        if (!sender.hasPermission("rexinvrestore.purge")) {
            messages().send(sender, "no-permission");
            return;
        }
        if (args.length < 2) {
            messages().send(sender, "usage-purge");
            return;
        }
        boolean confirmed = args.length >= 3 && args[2].equalsIgnoreCase("confirm");
        resolve(sender, args[1], target -> {
            if (!confirmed) {
                messages().send(sender, "purge-confirm", Placeholders.of("player", target.name()));
                return;
            }
            plugin.getBackups().purge(target.id()).whenComplete((count, error) -> {
                if (error != null) {
                    messages().send(sender, "storage-error");
                    return;
                }
                messages().send(sender, "purged", Placeholders.of(
                        "player", target.name(),
                        "count", String.valueOf(count == null ? 0 : count)));
            });
        });
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("rexinvrestore.reload")) {
            messages().send(sender, "no-permission");
            return;
        }
        plugin.reloadPlugin();
        messages().send(sender, "reload");
    }

    private void resolve(CommandSender sender, String name, java.util.function.Consumer<BackupRepository.KnownPlayer> then) {
        plugin.getBackups().findPlayer(name).whenComplete((found, error) -> {
            if (error != null) {
                messages().send(sender, "storage-error");
                return;
            }
            if (found == null || found.isEmpty()) {
                messages().send(sender, "unknown-player", Placeholders.of("player", name));
                return;
            }
            then.accept(found.get());
        });
    }

    private static String permissionFor(RestoreMode mode) {
        return switch (mode) {
            case INVENTORY -> "rexinvrestore.restore";
            case GIVE -> "rexinvrestore.give";
            case ENDER -> "rexinvrestore.enderchest";
            case XP -> "rexinvrestore.xp";
        };
    }

    private static List<String> causeKeys() {
        List<String> keys = new ArrayList<>();
        for (BackupCause cause : BackupCause.values()) {
            keys.add(cause.key());
        }
        return keys;
    }

    private static List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }

    private static List<String> filter(List<String> options, String token) {
        String prefix = token == null ? "" : token.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
